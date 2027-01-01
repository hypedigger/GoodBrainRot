package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Ce qui vole, tombe et brille : étincelles, braises, flocons, pétales, brume des cascades, oiseaux, éclairs.
// ===========================================================================
internal class WingFx(private val cap: Int = 900) {
    companion object { const val FIRE = 0; const val EMBER = 1; const val GOLD = 2; const val CYAN = 3; const val ROSE = 4; const val LIME = 5; const val PETAL = 6; const val SNOW = 7; const val PUFF = 8; const val LEAF = 9; const val RAIN = 10; const val ASH = 11; const val SHARD = 12; /** Fumée noire, étincelle violette. */ const val SOOT = 13; const val VIOLET = 14; /** La super flamme. */ const val SUPER = 15
        private val COL = arrayOf(floatArrayOf(1f, 0.50f, 0.16f), floatArrayOf(1f, 0.55f, 0.20f), floatArrayOf(1f, 0.82f, 0.42f), floatArrayOf(0.40f, 0.86f, 1f), floatArrayOf(1f, 0.50f, 0.62f), floatArrayOf(0.62f, 1f, 0.55f), floatArrayOf(1f, 0.80f, 0.84f), floatArrayOf(1f, 1f, 1f), floatArrayOf(0.92f, 0.95f, 1f), floatArrayOf(0.95f, 0.66f, 0.25f), floatArrayOf(0.75f, 0.84f, 0.95f), floatArrayOf(0.36f, 0.33f, 0.34f), floatArrayOf(0.70f, 0.92f, 1f), floatArrayOf(0.13f, 0.12f, 0.13f), floatArrayOf(0.72f, 0.45f, 1f)) }
    private val p = FloatArray(cap * 6); private val life = FloatArray(cap); private val span = FloatArray(cap); private val s0 = FloatArray(cap); private val s1 = FloatArray(cap); private val kind = IntArray(cap); private val id = IntArray(cap); private var next = 0; private var seed = 7; private var clock = 0f
    fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65535f }
    fun clear() { life.fill(0f) }
    fun add(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, t: Float, a: Float, b: Float, k: Int) { val i = next; next = (next + 1) % cap; val o = i * 6; p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = vx; p[o + 4] = vy; p[o + 5] = vz; life[i] = t; span[i] = t; s0[i] = a; s1[i] = b; kind[i] = k; id[i] = seed ushr 8 and 0xFFFF }
    fun step(dt: Float, l: Land) {
        clock += dt
        for (i in 0 until cap) { if (life[i] <= 0f) continue; life[i] -= dt; val o = i * 6; val k = kind[i]; val drag = when (k) { FIRE, SUPER -> 2.2f; GOLD, CYAN, ROSE, LIME, VIOLET -> 1.5f; PUFF, SOOT -> 0.8f; EMBER, SHARD -> 0.9f; else -> 0f }; val g = when (k) { FIRE, SUPER -> 7f; EMBER -> 1.5f; GOLD, CYAN, ROSE, LIME, VIOLET -> -4.5f; SHARD -> -16f; else -> 0f }; val q = 1f / (1f + drag * dt)
            p[o + 3] *= q; p[o + 4] = p[o + 4] * q + g * dt; p[o + 5] *= q; p[o] += p[o + 3] * dt; p[o + 1] += p[o + 4] * dt; p[o + 2] += p[o + 5] * dt
            if (k == PETAL || k == LEAF || k == SNOW || k == ASH) { p[o] += sin(clock * 1.7f + id[i]) * dt * 0.9f; p[o + 1] += cos(clock * 1.3f + id[i] * 0.7f) * dt * 0.35f } }
    }
    fun draw(s: Sprites) {
        for (i in 0 until cap) { if (life[i] <= 0f) continue; val o = i * 6; val u = 1f - life[i] / span[i]; val k = kind[i]; val c = COL[k.coerceAtMost(COL.lastIndex)]; val z = mix(s0[i], s1[i], u); val ph = id[i] * 0.013f
            when (k) {
                FIRE -> { val a = 1f - u; s.add(p[o], p[o + 1], p[o + 2], z, 1f, mix(0.80f, 0.22f, u), mix(0.45f, 0.05f, u), a * 0.85f, 0.25f, Sprites.SMOKE, ph + u * 2f, (id[i] % 97) / 97f) }
                SUPER -> { val a = min(1f, (1f - u) * 1.9f); s.add(p[o], p[o + 1], p[o + 2], z * 1.12f, 1f - u, 1f, 1f, a * 0.92f, 0.80f, Sprites.BLAZE, ph + u * 2.6f, (id[i] % 97) / 97f) }
                PUFF, SOOT -> s.add(p[o], p[o + 1], p[o + 2], z, c[0], c[1], c[2], (if (k == SOOT) 0.62f else 0.42f) * sin(u * PI_F), 1f, Sprites.SMOKE, ph + u, (id[i] % 97) / 97f)
                ASH -> s.add(p[o], p[o + 1], p[o + 2], z, c[0], c[1], c[2], 0.8f * step01(0f, 0.15f, u) * step01(1f, 0.85f, u), 1f, Sprites.LEAF, ph + clock * 1.6f)
                PETAL, LEAF -> { s.add(p[o], p[o + 1], p[o + 2], z, c[0], c[1], c[2], step01(0f, 0.12f, u) * step01(1f, 0.85f, u), 1f, Sprites.LEAF, ph + clock * (1f + (id[i] % 7) * 0.25f)); s.stretch(1.25f * (0.35f + 0.65f * abs(sin(clock * 2.1f + ph)))) }
                SNOW -> s.add(p[o], p[o + 1], p[o + 2], z, 1f, 1f, 1f, 0.85f * step01(0f, 0.12f, u) * step01(1f, 0.85f, u), 1f, Sprites.DOT)
                RAIN -> { s.add(p[o], p[o + 1], p[o + 2], z, c[0], c[1], c[2], 0.30f, 0.4f, Sprites.SPARK, 0.12f); s.stretch(16f) }
                SHARD -> s.add(p[o], p[o + 1], p[o + 2], z, c[0], c[1], c[2], 1f - u * u, 0.8f, Sprites.LEAF, ph + clock * 5f)
                else -> { val tw = 0.65f + 0.35f * sin(clock * 17f + id[i]); s.add(p[o], p[o + 1], p[o + 2], z * 2.6f, c[0], c[1], c[2], 0.75f * (1f - u * u) * tw, 0.15f, if (id[i] % 3 == 0) Sprites.STAR else Sprites.GLOW) }
            } }
    }
}

/** L'air d'un niveau : ce qui flotte partout autour, les cascades, les oiseaux et les grands événements. */
internal class WingAir(private val s: WingSim, private val stage: WingStage) {
    companion object { const val PETALS = 1; const val LEAVES = 2; const val SNOW = 3; const val SPARKS = 4; const val RAIN = 5; const val EMBERS = 6; const val FIREFLIES = 7; const val POLLEN = 8 }
    private val fx = stage.fx; private var debt = 0f; private var clock = 0f; private val set = s.land.set
    private val birds: Row? = if (s.plan.drift in intArrayOf(EMBERS, SPARKS) || s.plan.mood.night > 0.5f || s.plan.drift == RAIN) null else set.row(WingKit.bird(), 420f, false, floatArrayOf(0.62f, 9f, 0f, 1f)).also { it.n = 0; for (i in 0 until 27) set.put(it, 0f, 0f, 0f, 0f, 1.5f) }
    private val live = s.plan as? WingAlive
    init { live?.begin(s, stage) }

    fun update(dt: Float) {
        clock += dt; val k = when (s.plan.drift) { RAIN -> 190f; SNOW -> 60f; EMBERS -> 34f; SPARKS -> 14f; FIREFLIES -> 16f; POLLEN -> 14f; else -> 12f }; debt += k * dt; val v = if (s.show || s.speed < 1f) 4f else s.speed
        while (debt >= 1f) { debt -= 1f; val r = 26f * sqrt(fx.rnd()); val a = fx.rnd() * TAU_F; val x = stage.eye.x + cos(a) * r; val y = stage.eye.y + sin(a) * r * 0.6f; val z = stage.eye.z - 12f - (if (v > 6f) 46f * fx.rnd() + 14f else 40f * fx.rnd() - 14f)
            when (s.plan.drift) {
                PETALS -> fx.add(x, y + 4f, z, 1.6f, -0.9f, 0.6f, 5f, 0.17f, 0.17f, WingFx.PETAL); LEAVES -> fx.add(x, y + 5f, z, 1.2f, -1.3f, 0.5f, 5f, 0.22f, 0.22f, WingFx.LEAF); SNOW -> fx.add(x, y + 6f, z, 3.4f, -3.2f, 1f, 4f, 0.075f, 0.075f, WingFx.SNOW)
                RAIN -> fx.add(x, y + 14f, z, -4f, -38f, 2f, 0.8f, 0.045f, 0.045f, WingFx.RAIN); EMBERS -> { fx.add(x, y - 5f, z, 0.9f, 2.8f, 0f, 4f, 0.12f, 0.03f, WingFx.EMBER); if (fx.rnd() < 0.3f) fx.add(x, y + 6f, z, 0.7f, -1.2f, 0f, 5f, 0.12f, 0.12f, WingFx.ASH) }
                SPARKS -> fx.add(x, y - 3f, z, 0f, 1.1f, 0f, 4f, 0.09f, 0.03f, WingFx.GOLD); FIREFLIES -> fx.add(x, y, z, 0.8f, 0.5f, 0f, 4.5f, 0.12f, 0.12f, WingFx.LIME); POLLEN -> fx.add(x, y, z, 0.7f, 0.15f, 0.2f, 5f, 0.055f, 0.055f, WingFx.SNOW)
            } }
        // brume des cascades
        for ((i, m) in set.mists.withIndex()) { val d = -m.z - s.t; if (d < -60f || d > 520f) continue; for (k2 in 0..3) { val u = (clock * 0.20f + k2 / 4f + i * 0.17f) % 1f; stage.sprites.add(m.x + sin(i * 3f + k2 * 2f) * m.width * 0.4f, m.y + 1.0f + u * m.width * 0.75f, m.z + cos(i + k2 * 4f) * m.width * 0.3f, m.width * (0.45f + 0.75f * u), 0.92f, 0.97f, 1f, 0.42f * sin(u * PI_F), 1f, Sprites.SMOKE, i + u, (i * 0.37f + k2 * 0.21f) % 1f) } }
        // trois vols d'oiseaux en pointe, qui se laissent rattraper
        val b = birds; if (b != null) for (i in 0 until b.n) { val f = i / 9; val j = i % 9; val at = ((s.t * 0.62f + clock * 3f + f * 170f) % 510f) + s.t * 0.0f; val tt = s.t + 230f - at + f * 20f; val row = (j + 1) / 2; val g = if (j % 2 == 0) 1f else -1f; val px = s.plan.px(tt) + (f - 1) * 26f + 8f * sin(clock * 0.3f + f) + g * row * 1.7f; val py = s.plan.py(tt) + 13f + 5f * f + 1.5f * sin(clock * 0.7f + j) + (if (s.plan.lift(tt) > 14f) 6f else 0f); b.move(i, px, py, -(tt - row * 1.6f)); b.turn(i, 0f, 0f, 0.15f * sin(clock * 0.5f + f)) }
        live?.live(s, stage, dt)
    }
}

/** Un pays où quelque chose se passe : orage, éruption, bateaux, baleines des nuages… */
internal interface WingAlive { fun begin(s: WingSim, stage: WingStage); fun live(s: WingSim, stage: WingStage, dt: Float) }
