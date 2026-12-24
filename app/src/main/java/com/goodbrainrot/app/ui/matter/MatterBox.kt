package com.goodbrainrot.app.ui.matter

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La boîte et ce qui y vit : les doigts qui versent, les graines, les cailloux, les feux, le nuage, les trois petits
// jouets, les défis. Toujours sans Android ni dessin. Un seul fil s'en sert (celui du rendu).
// ===========================================================================

/** Les matières, dans l'ordre de la palette. [level] : 1 dès 3 ans, 2 dès 5 ans, 3 à partir de 7 ans. */
internal enum class Matter(val level: Int) {
    SAND(1), RAINBOW(1), WATER(1), SEEDS(1), SNOW(1), STONES(2), DYE(2), FIRE(2), FROST(2), LAVA(3), SPOON(1);

    companion object { fun upTo(level: Int): List<Matter> = entries.filter { it.level <= level } }
}

/** Les petits défis, du plus simple au plus savant. Facultatifs, sans temps ni perte. */
internal enum class Wonder(val level: Int) {
    FLOWER(1), POOL(1), FLOAT(1), LILY(1), ICE(2), GREEN(2), RAIN(2), STONE(3), GLASS(3);

    companion object { fun upTo(level: Int): List<Wonder> = entries.filter { it.level <= level } }
}

/** Un doigt posé. [age] : secondes depuis qu'il verse (la matière met un instant à tomber). */
internal class Pour {
    var on = false; var tool = Matter.SAND; var x = 0f; var z = 0f; var px = 0f; var pz = 0f; var age = 0f; var next = 0f
    /** Jouet tenu, ou -1. */
    var toy = -1
    /** Le doigt est déjà levé, mais un petit coup laisse quand même tomber une pincée. */
    var ending = false
    /** Couleur du colorant de ce doigt. */
    var ink = 0
}

internal class Plant(val x: Float, val z: Float, var kind: Int, val r: Float, val g: Float, val b: Float) {
    var y = 0f; var grow = 0f; var sleep = 0f; var turn = 0f; var size = 1f
    /** Teinte bue avec l'eau colorée. */
    var ir = r; var ig = g; var ib = b
}
internal class Pebble(val x: Float, val z: Float, val r: Float, val tone: Float, val turn: Float) { var fall = 0f; var y = 0f }
internal class Flame(val x: Float, val z: Float) { var life = 1f; var size = 0f; var y = 0f }
internal class Toy(val kind: Int) {
    var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var yaw = 0f
    var tiltX = 0f; var tiltZ = 0f; var cap = 0f; var squash = 0f; var held = false; var afloat = false; var rest = 0f
}

internal class MatterBox(nx: Int, nz: Int) {
    var sim = MatterSim(nx, nz); private set
    val pours = Array(FINGERS) { Pour() }
    val plants = ArrayList<Plant>(); val pebbles = ArrayList<Pebble>(); val flames = ArrayList<Flame>()
    val toys = Array(3) { Toy(it) }
    // le nuage : sa taille, et s'il pleut
    var cloud = 0f; var cloudX = BOX_W / 2; var cloudZ = BOX_D / 2; var raining = false
    var time = 0f
    /** Teinte du sable arc-en-ciel, 0..1. */
    var hue = 0f
    /** Prochain colorant : bleu, jaune, rose. */
    var ink = 0
    /** Vidage : 0 = non, sinon avance de 0 à 1. */
    var drain = 0f; private set
    /** Quelque chose a changé depuis le dernier enregistrement. */
    var dirty = false
    var rained = 0; var stones = 0

    private val undo = ArrayDeque<ByteArray>()
    val undoCount get() = undo.size
    private var goal: MatterBox? = null; private var goalT = 0f

    // ------------------------------------------------------------------ un pas
    fun tick() {
        val dt = MatterSim.STEP
        time += dt
        goal?.let { morph(it); return }
        if (drain > 0f) { drainTick(); toysTick(dt); return }
        for (p in pours) if (p.on) pour(p, dt) else p.age = 0f
        flamesTick(dt)
        sim.tick()
        cloudTick(dt); plantsTick(dt); pebblesTick(dt); toysTick(dt)
    }

    /** Lit et vide ce qui vient d'arriver. */
    inline fun takeEvents(f: (Int, Float, Float) -> Unit) {
        val e = sim.events
        for (k in 0 until sim.eventCount) { val t = e[k * 3].toInt(); if (t == MatterSim.STONE) stones++; f(t, e[k * 3 + 1], e[k * 3 + 2]) }
        sim.eventCount = 0
    }

    // ------------------------------------------------------------------ doigts
    /** Un doigt se pose en (x, z) : il prend un jouet s'il tombe dessus, sinon il verse [tool]. */
    fun press(id: Int, tool: Matter, x: Float, z: Float) {
        val p = pours[id]
        if (drain > 0f || goal != null) return
        val near = toys.filter { !it.held && hyp(it.x - x, it.z - z) < TOY_GRIP }.minByOrNull { hyp(it.x - x, it.z - z) }
        if (pours.none { it.on }) remember()
        p.on = true; p.ending = false; p.tool = tool; p.x = x; p.z = z; p.px = x; p.pz = z; p.age = 0f; p.next = 0f
        p.toy = near?.kind ?: -1
        near?.let { it.held = true; sim.event(MatterSim.HOP, it.x, it.z) }
        if (near == null && tool == Matter.DYE) { p.ink = ink; ink = (ink + 1) % INKS.size }
    }
    fun drag(id: Int, x: Float, z: Float) { val p = pours[id]; if (p.on) { p.x = x.coerceIn(0.02f, BOX_W - 0.02f); p.z = z.coerceIn(0.02f, BOX_D - 0.02f) } }
    fun release(id: Int) {
        val p = pours[id]
        if (p.on && p.toy < 0 && p.age < PINCH) { p.ending = true; return }
        if (p.on && p.toy >= 0) toys[p.toy].let { it.held = false; it.vy = 0f }
        p.on = false; p.toy = -1; p.age = 0f
    }

    private fun pour(p: Pour, dt: Float) {
        p.age += dt
        if (p.ending && p.age > PINCH) { p.on = false; p.age = 0f; return }
        if (p.toy >= 0) {
            val t = toys[p.toy]
            t.vx = (p.x - t.x) * 9f; t.vz = (p.z - t.z) * 9f; dirty = true
            return
        }
        dirty = true
        val lag = if (p.tool == Matter.SPOON || p.tool == Matter.FROST) 0f else FALL
        if (p.tool == Matter.RAINBOW) hue = (hue + dt / 15f) % 1f
        if (p.age < lag) { p.px = p.x; p.pz = p.z; return }
        // un geste rapide laisse une traînée continue
        val far = hyp(p.x - p.px, p.z - p.pz)
        val steps = (far / 0.05f).toInt().coerceIn(1, 6)
        for (s in 1..steps) {
            val a = s / steps.toFloat(); val x = p.px + (p.x - p.px) * a; val z = p.pz + (p.z - p.pz) * a
            drop(p, x, z, dt / steps)
        }
        p.px = p.x; p.pz = p.z
    }

    private val col = FloatArray(3)
    private fun drop(p: Pour, x: Float, z: Float, dt: Float) {
        val s = sim
        when (p.tool) {
            Matter.SAND -> s.addSand(x, z, 0.12f, 0.050f * dt, SAND_R, SAND_G, SAND_B)
            Matter.RAINBOW -> { rainbow(hue, col); s.addSand(x, z, 0.12f, 0.050f * dt, col[0], col[1], col[2]) }
            Matter.WATER -> {
                s.addWater(x, z, 0.11f, 0.085f * dt)
                // le jet creuse sa propre mare
                if (s.ground(s.at(x, z)) > 0.05f) s.dig(x, z, 0.25f, 0.13f * dt)
                if (p.age - FALL < 0.1f) s.event(MatterSim.SPLASH, x, z)
                if (s.water[s.at(x, z)] > 0.03f) s.ripple(x, z, 0.24f, 0.035f)
                douse(x, z)
            }
            Matter.SNOW -> { s.addSnow(x + (s.rnd() - 0.5f) * 0.34f, z + (s.rnd() - 0.5f) * 0.34f, 0.17f, 0.052f * dt); douse(x, z) }
            Matter.LAVA -> s.addLava(x, z, 0.11f, 0.042f * dt)
            Matter.DYE -> {
                p.next -= dt
                if (p.next <= 0f) { p.next = 0.16f; val c = INKS[p.ink]; s.addDye(x, z, 0.10f, c[0], c[1], c[2]); s.event(MatterSim.PLOP, x, z); if (s.water[s.at(x, z)] > 0.02f) s.ripple(x, z, 0.16f, 0.10f) }
            }
            Matter.FROST -> s.addHeat(x, z, 0.42f, -2.6f * dt)
            Matter.FIRE -> light(x, z)
            Matter.SPOON -> {
                s.dig(x, z, 0.21f, 0.55f * dt)
                pebbles.firstOrNull { it.fall >= 1f && hyp(it.x - x, it.z - z) < 0.12f }?.let { lift(it) }
                plants.firstOrNull { hyp(it.x - x, it.z - z) < 0.08f }?.let { plants.remove(it); s.event(MatterSim.PETALS, it.x, it.z) }
            }
            Matter.SEEDS -> {
                p.next -= dt
                if (p.next <= 0f) {
                    p.next = 0.07f
                    sow(x + (s.rnd() - 0.5f) * 0.36f, z + (s.rnd() - 0.5f) * 0.36f)
                }
            }
            Matter.STONES -> {
                p.next -= dt
                if (p.next <= 0f) {
                    p.next = 0.24f
                    val r = 0.085f + s.rnd() * 0.065f
                    if (pebbles.size < MAX_PEBBLES) pebbles.add(Pebble((x + (s.rnd() - 0.5f) * 0.05f).coerceIn(r, BOX_W - r), (z + (s.rnd() - 0.5f) * 0.05f).coerceIn(r, BOX_D - r), r, s.rnd(), s.rnd() * 6.28f))
                }
            }
        }
    }

    private fun douse(x: Float, z: Float) {
        val f = flames.firstOrNull { hyp(it.x - x, it.z - z) < 0.2f } ?: return
        if (f.life > 0.05f) { f.life = 0.05f; sim.event(MatterSim.DOUSE, f.x, f.z) }
    }

    fun light(x: Float, z: Float) {
        val i = sim.at(x, z)
        if (sim.water[i] > 0.02f || sim.ice[i] > 0.01f || sim.snow[i] > 0.03f) { sim.addHeat(x, z, 0.3f, 0.05f); if (sim.ticks % 12L == 0L) sim.event(MatterSim.STEAM, x, z); return }
        val near = flames.minByOrNull { hyp(it.x - x, it.z - z) }
        if (near != null && hyp(near.x - x, near.z - z) < 0.26f) { near.life = min(1f, near.life + 0.02f); return }
        if (flames.size < MAX_FLAMES) { flames.add(Flame(x.coerceIn(0.12f, BOX_W - 0.12f), z.coerceIn(0.12f, BOX_D - 0.12f))); sim.event(MatterSim.IGNITE, x, z) }
    }

    fun sow(x: Float, z: Float) {
        if (x < 0.06f || z < 0.06f || x > BOX_W - 0.06f || z > BOX_D - 0.06f || plants.size >= MAX_PLANTS) return
        if (plants.any { hyp(it.x - x, it.z - z) < 0.13f }) return
        val i = sim.at(x, z)
        if (sim.lava[i] > 0f || sim.ice[i] > 0f || sim.temp[i] > 0.6f) return
        val s = sim
        val c = PETALS[(s.rnd() * PETALS.size).toInt() % PETALS.size]
        val k = if (s.water[i] > 0.05f) LILY else (s.rnd() * 4f).toInt() % 4
        plants.add(Plant(x, z, k, c[0], c[1], c[2]).also { it.turn = s.rnd() * 6.28f; it.size = 0.8f + s.rnd() * 0.45f; it.y = s.ground(i) })
    }

    private fun lift(p: Pebble) { sim.addRock(p.x, p.z, p.r, -p.r * PEBBLE_H); pebbles.remove(p); sim.event(MatterSim.HOP, p.x, p.z) }

    // ------------------------------------------------------------------ ce qui vit
    private fun plantsTick(dt: Float) {
        val s = sim
        var i = plants.size - 1
        while (i >= 0) {
            val p = plants[i]; val c = s.at(p.x, p.z)
            val w = s.water[c]
            val y = s.ground(c) + (if (p.kind == LILY) w else 0f)
            p.y += (y - p.y) * 0.2f
            if (p.grow < 0.12f) { if (w > 0.06f) p.kind = LILY else if (p.kind == LILY && w < 0.02f) p.kind = (p.turn * 10f).toInt() % 4 }
            if (s.lava[c] > 0.01f || s.temp[c] > 0.85f) { plants.removeAt(i); if (p.grow > 0.3f) s.event(MatterSim.PETALS, p.x, p.z); i--; continue }
            val cold = s.temp[c] < -0.15f || s.snow[c] > 0.03f || (p.kind == LILY && s.ice[c] > 0.01f)
            p.sleep += ((if (cold) 1f else 0f) - p.sleep) * 0.03f
            val fed = if (p.kind == LILY) w > 0.02f else s.wet[c] > 0.28f
            if (fed && !cold && p.grow < 1f) {
                p.grow = min(1f, p.grow + dt / GROW_S)
                // l'eau colorée monte dans les pétales
                val q = s.dc[c] + s.dm[c] + s.dy[c]
                if (q > 0.0004f) { val m = max(s.dc[c], max(s.dm[c], s.dy[c])); p.ir += (1f - 0.9f * s.dc[c] / m - p.ir) * 0.02f; p.ig += (1f - 0.9f * s.dm[c] / m - p.ig) * 0.02f; p.ib += (1f - 0.9f * s.dy[c] / m - p.ib) * 0.02f }
                if (p.grow >= 1f) { dirty = true; s.event(if (p.kind == LILY) MatterSim.LILY else MatterSim.BLOOM, p.x, p.z) }
            }
            i--
        }
    }

    private fun pebblesTick(dt: Float) {
        for (k in pebbles.indices) {
            val p = pebbles[k]
            if (p.fall < 1f) {
                p.fall += dt / 0.26f
                if (p.fall >= 1f) {
                    p.fall = 1f
                    val c = sim.at(p.x, p.z)
                    if (sim.water[c] > 0.02f) { sim.ripple(p.x, p.z, 0.32f, 0.7f); sim.event(MatterSim.SPLASH, p.x, p.z) } else sim.event(MatterSim.PLOP, p.x, p.z)
                    if (sim.ice[c] > 0f) sim.addSand(p.x, p.z, p.r, 0.000001f, SAND_R, SAND_G, SAND_B)
                    sim.addRock(p.x, p.z, p.r, p.r * PEBBLE_H)
                }
            }
            p.y = sim.sample(p.x, p.z) { sim.rock[it] + sim.sand[it] } - p.r * PEBBLE_H * 0.85f
        }
    }

    private fun flamesTick(dt: Float) {
        var i = flames.size - 1
        while (i >= 0) {
            val f = flames[i]; val c = sim.at(f.x, f.z)
            f.y = sim.sample(f.x, f.z) { sim.rock[it] + sim.sand[it] }
            if ((sim.water[c] > 0.02f || sim.snow[c] > 0.03f) && f.life > 0.05f) { f.life = 0.05f; sim.event(MatterSim.DOUSE, f.x, f.z) }
            if (sim.lava[c] > 0.02f) f.life = min(f.life, 0.02f)
            f.life -= dt / FIRE_S
            f.size += (min(1f, f.life * 6f) - f.size) * 0.07f
            if (f.life <= 0f && f.size < 0.04f) { flames.removeAt(i); i--; continue }
            if (f.life > 0.05f) sim.keepHot(f.x, f.z, 0.52f, 1.28f * min(1f, f.size))
            i--
        }
    }

    private fun cloudTick(dt: Float) {
        val s = sim
        val v = s.vapor
        val want = if (v > 0.0015f) min(1f, 0.35f + v / RAIN_FROM * 0.65f) else 0f
        cloud += (want - cloud) * 0.02f
        if (cloud < 0.01f) {
            // le prochain nuage se formera au-dessus de ce qui fume
            var c = -1; for (e in 0 until s.eventCount) { val k = s.events[e * 3].toInt(); if (k == MatterSim.STEAM || k == MatterSim.HISS) c = e }
            if (c >= 0) { cloudX = s.events[c * 3 + 1].coerceIn(0.7f, BOX_W - 0.7f); cloudZ = s.events[c * 3 + 2].coerceIn(0.7f, BOX_D - 0.7f) }
        }
        cloudX = (cloudX + sin(time * 0.21f) * 0.06f * dt).coerceIn(0.6f, BOX_W - 0.6f)
        cloudZ = (cloudZ + cos(time * 0.17f) * 0.09f * dt).coerceIn(0.6f, BOX_D - 0.6f)
        if (!raining && v > RAIN_FROM && cloud > 0.85f) { raining = true; rained++; s.event(MatterSim.RAIN, cloudX, cloudZ) }
        if (raining) {
            repeat(3) {
                val m = min(s.vapor, max(0.0016f * dt * 4f, s.vapor * 0.12f * dt))
                if (m > 0f) { s.vapor -= m; s.addWater(cloudX + (s.rnd() - 0.5f) * 1.05f, cloudZ + (s.rnd() - 0.5f) * 1.05f, s.dx * 1.6f, m) }
            }
            if (s.vapor <= 0.0002f) { s.vapor = 0f; raining = false; dirty = true }
        }
    }

    private fun toysTick(dt: Float) {
        val s = sim
        for (t in toys) {
            val c = s.at(t.x, t.z)
            val w = s.water[c]; val icy = s.ice[c] > 0.01f
            val solid = s.sample(t.x, t.z) { i -> s.rock[i] + s.sand[i] + s.lava[i] + (if (s.ice[i] > 0.01f) s.water[i] + s.ice[i] else 0f) + s.snow[i] * 0.9f }
            t.rest = solid
            t.squash *= 0.86f
            // la neige qui tombe dessus lui fait un bonnet
            t.cap += ((if (s.snow[c] > 0.02f && s.temp[c] < 0.1f) 1f else 0f) - t.cap) * 0.01f
            if (t.held) {
                t.x += t.vx * dt; t.z += t.vz * dt; t.y += (solid + max(w, 0f) + 0.34f - t.y) * 0.18f
                t.tiltZ += (-t.vx * 0.10f - t.tiltZ) * 0.2f; t.tiltX += (t.vz * 0.10f - t.tiltX) * 0.2f
                t.afloat = false
            } else {
                val float = w > 0.075f && !icy
                val floor = if (float) max(solid, s.ground(c) + w - 0.075f) else solid
                t.afloat = float && t.y < floor + 0.03f
                if (t.y > floor + 0.004f) {
                    t.vy -= 7f * dt; t.y += t.vy * dt
                    if (t.y <= floor) {
                        if (t.vy < -0.8f) { t.squash = 1f; if (float) { s.ripple(t.x, t.z, 0.4f, 0.6f); s.event(MatterSim.SPLASH, t.x, t.z) } else s.event(MatterSim.PLOP, t.x, t.z) }
                        t.y = floor; t.vy = 0f
                    }
                } else { t.y += (floor - t.y) * 0.25f; t.vy = 0f }
                // pente, courant, bords
                val e = 0.12f
                val gx = (s.sample(t.x + e, t.z) { s.ground(it) } - s.sample(t.x - e, t.z) { s.ground(it) }) / (2 * e)
                val gz = (s.sample(t.x, t.z + e) { s.ground(it) } - s.sample(t.x, t.z - e) { s.ground(it) }) / (2 * e)
                if (float) {
                    t.vx += (s.vx[c] * 0.8f - t.vx) * 0.05f; t.vz += (s.vz[c] * 0.8f - t.vz) * 0.05f
                    t.tiltX += (sin(time * 1.7f + t.kind) * 0.09f - t.tiltX) * 0.08f; t.tiltZ += (sin(time * 1.3f + t.kind * 2f) * 0.10f - t.tiltZ) * 0.08f
                } else if (t.y < floor + 0.02f) {
                    val g = sqrt(gx * gx + gz * gz); val a = if (g > 0.75f) (g - 0.75f) * 5f else 0f
                    t.vx = (t.vx - gx * a * dt) * 0.90f; t.vz = (t.vz - gz * a * dt) * 0.90f
                    t.tiltX += (gz.coerceIn(-0.7f, 0.7f) * 0.55f - t.tiltX) * 0.1f; t.tiltZ += (-gx.coerceIn(-0.7f, 0.7f) * 0.55f - t.tiltZ) * 0.1f
                }
                // trop chaud : il s'éloigne d'un bond
                if (s.temp[c] > 0.45f && t.y < floor + 0.02f) {
                    var ax = 0f; var az = 0f; var best = 9f
                    for (k in 0 until 8) { val a = k * 0.785f; val h = s.temp[s.at(t.x + cos(a) * 0.42f, t.z + sin(a) * 0.42f)] + (if (t.x + cos(a) * 0.4f !in 0.2f..BOX_W - 0.2f || t.z + sin(a) * 0.4f !in 0.2f..BOX_D - 0.2f) 2f else 0f); if (h < best) { best = h; ax = cos(a); az = sin(a) } }
                    t.vx = ax * 0.8f; t.vz = az * 0.8f; t.vy = 2f; t.y += 0.02f; s.event(MatterSim.HOP, t.x, t.z)
                }
                t.x += t.vx * dt; t.z += t.vz * dt
                if (abs(t.vx) + abs(t.vz) > 0.25f && float) t.yaw += (t.vx - t.vz) * 0.4f * dt
            }
            for (o in toys) if (o !== t) { val a = t.x - o.x; val b = t.z - o.z; val d = hyp(a, b); if (d < 0.30f) { val q = (0.30f - d) * 0.3f / (d + 0.001f); if (!t.held) { t.x += a * q + 0.0005f; t.z += b * q } } }
            t.x = t.x.coerceIn(0.17f, BOX_W - 0.17f); t.z = t.z.coerceIn(0.17f, BOX_D - 0.17f)
        }
    }

    // ------------------------------------------------------------------ vider, annuler
    /** Tout s'écoule par le milieu, puis un lit de sable neuf reste au fond. On peut encore annuler. */
    fun empty() {
        if (drain > 0f || goal != null) return
        remember(); drain = 0.0001f; dirty = true
        for (p in pours) { p.on = false; p.toy = -1 }
        for (t in toys) t.held = false
        flames.clear(); raining = false
    }
    private fun drainTick() {
        val s = sim
        drain += MatterSim.STEP / DRAIN_S
        val t = drain
        for (i in 0 until s.n) {
            val d = hyp(s.xOf(i) - BOX_W / 2, s.zOf(i) - BOX_D / 2) / 2.5f
            val p = ((t * 1.55f - (1f - d) * 0.35f) * 3f).coerceIn(0f, 1f)
            if (p <= 0f) continue
            val k = 0.085f * p
            val hole = if (t < 0.72f) BED * (0.06f + 1.5f * d * d) else BED + wave(s.xOf(i), s.zOf(i)) * 0.4f
            s.rock[i] *= 1f - k; s.sand[i] += (min(hole, BED * 1.3f) - s.sand[i]) * k
            s.lava[i] *= 1f - k * 1.6f; s.ice[i] *= 1f - k * 1.6f; s.snow[i] *= 1f - k * 1.6f; s.water[i] *= 1f - k * 1.3f
            s.dc[i] *= 1f - k; s.dm[i] *= 1f - k; s.dy[i] *= 1f - k; s.temp[i] *= 0.9f; s.hot[i] *= 0.93f; s.glass[i] *= 1f - k; s.stone[i] *= 1f - k; s.bake[i] = 0f; s.wet[i] *= 1f - k; s.foam[i] *= 0.95f
            val q = if (t > 0.55f) 0.10f else 0.012f
            s.cr[i] += (SAND_R - s.cr[i]) * q; s.cg[i] += (SAND_G - s.cg[i]) * q; s.cb[i] += (SAND_B - s.cb[i]) * q
            s.stir[i] = 0.8f * (1f - t)
        }
        for (p in plants) p.grow *= 0.94f
        if (t > 0.5f) { plants.clear(); pebbles.clear() } else for (p in pebbles) p.y = s.sample(p.x, p.z) { s.rock[it] + s.sand[it] } - p.r * 0.7f
        cloud *= 0.95f; s.vapor = 0f
        if (t >= 1f) {
            for (i in 0 until s.n) { s.rock[i] = 0f; s.sand[i] = BED + wave(s.xOf(i), s.zOf(i)) * 0.4f; s.lava[i] = 0f; s.ice[i] = 0f; s.snow[i] = 0f; s.water[i] = 0f; s.dc[i] = 0f; s.dm[i] = 0f; s.dy[i] = 0f; s.temp[i] = 0f; s.hot[i] = 0f; s.glass[i] = 0f; s.stone[i] = 0f; s.wet[i] = 0f; s.foam[i] = 0f; s.cr[i] = SAND_R; s.cg[i] = SAND_G; s.cb[i] = SAND_B }
            goldenLayers(); s.wake(); drain = 0f; dirty = true      // (un enregistrement a pu avoir lieu au milieu)
        }
    }

    private fun remember() { undo.addLast(MatterCodec.pack(this)); while (undo.size > UNDO) undo.removeFirst() }
    /** Revient à l'état d'avant le dernier geste, en fondu. */
    fun undo(): Boolean {
        if (goal != null || drain > 0f) return false
        val b = undo.removeLastOrNull() ?: return false
        for (p in pours) { p.on = false; p.toy = -1 }
        for (t in toys) t.held = false
        val g = MatterBox(sim.nx, sim.nz)
        if (!MatterCodec.unpack(b, g)) return false
        goal = g; goalT = 0f; dirty = true
        return true
    }
    private fun morph(g: MatterBox) {
        goalT += MatterSim.STEP / 0.45f
        val a = sim; val b = g.sim
        if (goalT >= 1f) { a.copyFrom(b); takeObjects(g); goal = null; dirty = true; return }
        val k = goalT * goalT * 0.4f + 0.05f
        for (l in 0 until MatterCodec.LAYERS) { val u = MatterCodec.layer(a, l); val v = MatterCodec.layer(b, l); for (i in 0 until a.n) u[i] += (v[i] - u[i]) * k }
        for (i in toys.indices) { val t = toys[i]; val o = g.toys[i]; t.x += (o.x - t.x) * k; t.z += (o.z - t.z) * k; t.y += (o.y - t.y) * k }
        for (p in plants) if (g.plants.none { it.x == p.x && it.z == p.z }) p.grow *= 0.88f
    }
    fun takeObjects(g: MatterBox) {
        plants.clear(); plants.addAll(g.plants); pebbles.clear(); pebbles.addAll(g.pebbles); flames.clear(); flames.addAll(g.flames)
        for (i in toys.indices) { val t = toys[i]; val o = g.toys[i]; t.x = o.x; t.y = o.y; t.z = o.z; t.yaw = o.yaw; t.cap = o.cap; t.vx = 0f; t.vy = 0f; t.vz = 0f }
        cloud = g.cloud; cloudX = g.cloudX; cloudZ = g.cloudZ; raining = g.raining
    }

    /** Change la finesse de la grille sans rien changer au contenu. */
    fun resize(nx: Int, nz: Int) {
        if (nx == sim.nx && nz == sim.nz || goal != null) return
        val s = MatterSim(nx, nz); s.copyFrom(sim); sim = s
    }

    // ------------------------------------------------------------------ défis
    fun done(w: Wonder): Boolean = when (w) {
        Wonder.FLOWER -> plants.any { it.kind != LILY && it.grow >= 1f }
        Wonder.LILY -> plants.any { it.kind == LILY && it.grow >= 1f }
        Wonder.POOL -> sim.share { sim.water[it] + sim.ice[it] > 0.02f } > 0.55f
        Wonder.FLOAT -> toys.any { it.afloat && !it.held }
        Wonder.ICE -> sim.share { sim.ice[it] > 0.012f } > 0.02f
        Wonder.GREEN -> sim.share { green(it) } > 0.012f
        Wonder.RAIN -> rained > 0
        Wonder.STONE -> stones > 0
        Wonder.GLASS -> sim.share { sim.glass[it] > 0.5f } > 0.002f
    }
    private fun green(i: Int): Boolean { val c = sim.dc[i]; val y = sim.dy[i]; return sim.water[i] > 0.01f && c + y > 0.0012f && min(c, y) > 0.35f * max(c, y) && sim.dm[i] < 0.5f * min(c, y) }

    // ------------------------------------------------------------------ la première boîte
    fun wave(x: Float, z: Float) = 0.035f * sin(x * 2.3f + 0.6f) * cos(z * 1.7f) + 0.018f * sin(x * 5.1f + z * 3.3f)

    /** Une boîte neuve : du sable doré, à peine ondulé. */
    fun plain() {
        val s = sim
        for (i in 0 until s.n) { s.sand[i] = BED + wave(s.xOf(i), s.zOf(i)) * 0.4f; s.cr[i] = SAND_R; s.cg[i] = SAND_G; s.cb[i] = SAND_B }
        goldenLayers(); s.wake(); placeToys()
    }

    /** La toute première boîte : des dunes de trois couleurs autour d'un petit lac, pour donner envie d'y mettre les doigts. */
    fun welcome() {
        val s = sim
        for (i in 0 until s.n) {
            val x = s.xOf(i); val z = s.zOf(i)
            var h = 0.31f + wave(x, z)
            for (d in DUNES) { val a = (x - d[0]) / d[2]; val b = (z - d[1]) / d[2]; h += d[3] * exp(-(a * a + b * b) * 1.6f) }
            val a = (x - 1.5f) / 0.74f; val b = (z - 2.02f) / 0.78f; val l = a * a + b * b
            h = h * (1f - exp(-l * l * 0.9f) * 0.88f)
            s.sand[i] = h.coerceIn(0.02f, BOX_H - 0.1f)
            val c = welcomeColor(x, z)
            s.cr[i] = (c shr 16 and 255) / 255f; s.cg[i] = (c shr 8 and 255) / 255f; s.cb[i] = (c and 255) / 255f
            if (l < 1.6f) s.water[i] = max(0f, 0.25f - s.sand[i])
        }
        s.paintLayers { i, y ->
            // des rubans de couleur dans l'épaisseur, comme dans une bouteille de sable
            val q = y * 9f + 1.3f * sin(s.xOf(i) * 1.9f + 0.4f) + 1.1f * sin(s.zOf(i) * 1.5f)
            when (((q % 4f) + 4f).toInt() % 4) { 0 -> GOLD; 1 -> PINK; 2 -> GOLD; else -> BLUE }
        }
        s.wake(); placeToys()
        repeat(240) { s.tick() }
        for ((x, z) in listOf(0.45f to 1.55f, 2.62f to 2.75f, 0.62f to 2.95f)) { sow(x, z); plants.lastOrNull()?.let { it.grow = 1f; it.kind = plants.size % 4 } }
        repeat(30) { tick() }
        s.eventCount = 0; dirty = false
    }
    private fun welcomeColor(x: Float, z: Float): Int {
        val q = sin(x * 1.75f + 0.5f) + 1.15f * sin(z * 1.55f - 0.4f) + 0.35f * sin(x * 4.2f - z * 2.1f)
        return if (q > 0.75f) PINK else if (q < -0.55f) BLUE else GOLD
    }
    private fun goldenLayers() = sim.paintLayers { i, y -> if (((y * 22f + sin(sim.xOf(i) * 2f + sim.zOf(i))).toInt() and 1) == 0) GOLD else 0xE2A05A }
    fun placeToys() {
        val at = arrayOf(floatArrayOf(0.62f, 1.05f, 0.5f), floatArrayOf(2.42f, 1.02f, -0.45f), floatArrayOf(2.35f, 3.2f, -0.35f))
        for (i in toys.indices) { val t = toys[i]; t.x = at[i][0]; t.z = at[i][1]; t.yaw = at[i][2]; t.y = sim.ground(sim.at(t.x, t.z)) }
    }

    companion object {
        /** Durée du plus court versement, en secondes. */
        const val PINCH = 0.42f
        const val FINGERS = 6
        const val FALL = 0.20f
        const val MAX_PLANTS = 90; const val MAX_PEBBLES = 60; const val MAX_FLAMES = 10
        const val GROW_S = 4.5f; const val FIRE_S = 26f; const val DRAIN_S = 2.6f
        const val RAIN_FROM = 0.010f
        const val PEBBLE_H = 0.95f
        const val TOY_GRIP = 0.20f
        const val LILY = 4
        const val UNDO = 8
        const val GOLD = 0xF0A95C; const val PINK = 0xF27DB8; const val BLUE = 0x8C8CF0
        const val SAND_R = 0xF0 / 255f; const val SAND_G = 0xA9 / 255f; const val SAND_B = 0x5C / 255f
        /** Bleu, jaune, rose : ce qu'ils retirent de rouge, de vert et de bleu à la lumière. */
        val INKS = arrayOf(floatArrayOf(1f, 0.28f, 0f), floatArrayOf(0f, 0.08f, 1f), floatArrayOf(0.02f, 1f, 0.25f))
        private val PETALS = arrayOf(floatArrayOf(1f, 0.45f, 0.62f), floatArrayOf(1f, 0.80f, 0.22f), floatArrayOf(0.98f, 0.96f, 1f), floatArrayOf(0.68f, 0.50f, 0.98f), floatArrayOf(1f, 0.42f, 0.30f))
        private val DUNES = arrayOf(floatArrayOf(0.35f, 0.4f, 0.62f, 0.26f), floatArrayOf(2.6f, 0.55f, 0.7f, 0.22f), floatArrayOf(0.3f, 3.3f, 0.6f, 0.17f), floatArrayOf(2.75f, 2.2f, 0.45f, 0.15f), floatArrayOf(1.7f, 3.8f, 0.6f, 0.15f))
        private val CANDY = arrayOf(0xF27DB8, 0xA26BE8, 0x4C8DF0, 0x2FC4D6, 0x5BCB6B, 0xFFD23F, 0xFF8A3D, 0xF2505D)
        fun rainbow(h: Float, out: FloatArray) {
            val q = h * CANDY.size; val i = q.toInt() % CANDY.size; val a = CANDY[i]; val b = CANDY[(i + 1) % CANDY.size]
            // chaque couleur tient un moment, puis glisse vers la suivante
            var t = ((q - q.toInt()) - 0.55f) / 0.45f; t = t.coerceIn(0f, 1f); t = t * t * (3 - 2 * t)
            for (c in 0..2) { val s = 16 - 8 * c; out[c] = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t) / 255f }
        }
        fun hyp(a: Float, b: Float) = sqrt(a * a + b * b)
    }
}

/** Les finesses possibles de la grille, de la plus légère à la plus fine. */
internal val MATTER_GRIDS = listOf(72 to 96, 96 to 128, 120 to 160)
