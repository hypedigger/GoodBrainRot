package com.goodbrainrot.app.ui.party

import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import com.goodbrainrot.app.ui.mascot.MascotSink
import com.goodbrainrot.app.ui.clay.ToyDraw
import com.goodbrainrot.app.ui.clay.ToyScene
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * La fête : la mascotte apporte le gâteau, le pose, et l'enfant souffle les bougies, avec son souffle ([breath]) ou du
 * bout du doigt ([swipe]). Rien ne presse, rien ne rate : une bougie qui résiste penche sa flamme, et l'on recommence.
 */
internal class PartyScene(val mascot: Mascot, candles: Int, seed: Int = 5) : ToyScene {
    enum class Event { SET_DOWN, READY, OUT, ALL_OUT, LIT, POP, GIFT, TICKLE }
    /** Appelé depuis le fil du dessin. */
    @Volatile var onEvent: (Event) -> Unit = {}
    /** Force du souffle entendu par le micro, de 0 à 1. */
    @Volatile var breath = 0f
    /** Le rideau : la mascotte n'entre qu'une fois la fête ouverte. */
    @Volatile var open = true

    class Candle(val x: Float, val z: Float, val tough: Float, val color: Int) {
        var lit = true; var heat = 1f; var wind = 0f; var side = 0f; var gust = 0f; var grow = 0f; var smoke = 9f; val phase = x * 7f + z * 5f
    }
    val count = candles.coerceIn(1, 10)
    private val rnd = kotlin.random.Random(seed)
    val candles: List<Candle> = List(count) { k ->
        // une au milieu si elle est seule, sinon en rond ; à partir de sept, deux au milieu
        val inner = if (count >= 7) 2 else 0; val n = count - inner
        val (r, a) = if (count == 1) 0f to 0f else if (k < inner) 0.13f to (k * PI.toFloat() + 0.5f) else (if (count >= 7) 0.43f else if (count <= 3) 0.26f else 0.36f) to ((k - inner) * 2f * PI.toFloat() / n + PI.toFloat() / 2f + 0.25f)
        Candle(r * cos(a), r * sin(a) * 0.96f, 0.75f + 0.5f * rnd.nextFloat(), k % PartyToys.CANDLE_PALS.size)
    }
    val left: Int get() = candles.count { it.lit }
    @Volatile var ready = false; private set
    private var done = false

    private class Balloon(val u: Float, val h: Float, val z: Float, val size: Float, val color: Int) { var x = 0f; var y = 0f; var dx = 0f; var dy = 0f; var vx = 0f; var vy = 0f; var gone = -1f; var grow = 1f }
    private class Gift(val x: Float, val z: Float, val yaw: Float, val size: Float, val color: Int) { var hop = 0f; var hopV = 0f; var lid = 0f; var lidV = 0f; var px = 0f }
    private class Slip { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var t = 0f; var w = 0f; var vt = 0f; var vw = 0f; var life = 0f; var rgb = 0; var size = 0f }
    private class Puff { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var age = 0f; var size = 0f; var force = 0f; var rgb = 0xFFFFFF }

    private val balloons = listOf(
        Balloon(-0.80f, 0.66f, -1.3f, 0.95f, 1), Balloon(0.80f, 0.60f, -1.2f, 1.05f, 0), Balloon(-0.52f, 0.80f, -2.0f, 0.85f, 4), Balloon(0.52f, 0.78f, -2.1f, 0.90f, 2),
        Balloon(-0.98f, 0.44f, -0.7f, 0.80f, 5), Balloon(0.99f, 0.40f, -0.6f, 0.78f, 3)
    )
    private val gifts = listOf(Gift(-0.62f, -1.5f, 0.35f, 1.0f, 1), Gift(0.62f, -1.4f, -0.45f, 1.1f, 0), Gift(0.93f, -0.3f, 0.5f, 0.72f, 2))
    private val slips = Array(190) { Slip() }; private var slipAt = 0
    private val puffs = Array(60) { Puff() }; private var puffAt = 0
    private val dots = List(14) { floatArrayOf(rnd.nextFloat() * 2f - 1f, 0.35f + rnd.nextFloat() * 0.65f, 0.10f + 0.16f * rnd.nextFloat(), rnd.nextFloat() * 6.28f, rnd.nextInt(4).toFloat()) }

    private val g = ToyDraw(); private val sprites = ToySprites(320); private val o = FloatArray(3)
    private var tall = 4f; private var wide = 8f; private var aspect = 2f; private var fine = true
    private var time = 0f; private var start = 0f; private var glow = 1f; private var rain = 0f
    // la mascotte : où elle est, vers où elle regarde ; le gâteau qu'elle porte
    private var mx = 0f; private var my = 0f; private var mz = 0f; private var yaw = 0f; private var cx = 0f; private var cy = 0f; private var cz = CAKE_Z; private var hopped = false; private var laid = false
    private var cakeSquash = 0f; private var cakeV = 0f
    private var swipeX = -9f; private var swipeY = 0f

    /** Parts de la hauteur à laisser libres, en haut (l'heure) et en bas (le bouton) : le chapeau et le gâteau entier tiennent entre les deux. */
    /** Couché, la scène se décale un peu vers la gauche : le bouton a sa place à droite du gâteau. */
    private var side = 0f
    private var top = 0.05f; private var bottom = 0.05f; private var points = 0
    @Synchronized fun free(top: Float, bottom: Float) { if (top != this.top || bottom != this.bottom) { this.top = top; this.bottom = bottom; if (points > 0) shape(aspect, points) } }

    @Synchronized override fun shape(aspect: Float, height: Int) {
        this.aspect = aspect; points = height
        // assez de place pour la mascotte et son gâteau, en hauteur comme en largeur
        side = if (aspect > 1.2f) 0.20f else 0f; tall = max(4.2f, 3.25f / aspect); var ty = 1.52f; val room = (1f - top - bottom).coerceIn(0.4f, 1f)
        repeat(5) {
            val fov = 0.40f; val d = tall / 2f / tan(fov / 2f)
            g.eye[0] = side; g.eye[1] = ty + d * 0.17f; g.eye[2] = d
            MascotDraw.camera(g.vp, fov, aspect, side, g.eye[1], d, side, ty, 0f)
            // du pompon du chapeau au bord de l'assiette
            g.project(0f, 3.42f, STEP_Z, o); val hat = o[1]; g.project(0f, 0.03f, CAKE_Z + 0.88f, o); val plate = o[1]
            if (it < 4) { val need = plate - hat; if (need > room) tall *= need / room * 1.004f else ty += (1f - bottom - (room - need) * 0.42f - plate) * tall }
        }
        wide = tall * aspect; fine = height * 2.4f / tall > 640f; g.px = tall / height * 1.2f
        for (b in balloons) { b.x = b.u * (wide * 0.5f - 0.35f) * (1f - b.z * 0.05f); b.y = ty - tall * 0.5f + tall * (0.10f + 0.88f * b.h) + b.z * -0.10f }
        for (q in gifts) q.px = q.x * min(3.9f, wide * 0.5f - 0.35f)
    }

    // ------------------------------------------------------------------------------- ce que fait l'enfant
    /** Un doigt à (x, y), de 0 à 1 ; [first] : il vient de se poser. Le vent suit le doigt. */
    @Synchronized fun swipe(x: Float, y: Float, first: Boolean) {
        val vx = if (first || swipeX < -1f) 0f else (x - swipeX) * wide; val vy = if (first || swipeX < -1f) 0f else (y - swipeY) * tall
        swipeX = x; swipeY = y
        if (ready) {
            val speed = min(1f, hypot(vx, vy) * 3.2f); var near = 9f
            for (c in candles) {
                g.project(cx + c.x, cy + PartyToys.CAKE_TOP + PartyToys.WICK + 0.07f, cz + c.z, o)
                val e = hypot((x - o[0]) * wide, (y - o[1]) * tall); near = min(near, e)
                val k = 1f - e / 0.50f
                if (c.lit && k > 0f) { c.gust = max(c.gust, (if (first) 1.2f else 0.75f + speed) * (0.55f + 0.75f * k)); c.side = (if (first) (if (x < o[0]) 0.7f else -0.7f) else vx * 6f).coerceIn(-1f, 1f) }
            }
            if (near < 1.1f && left > 0) for (i in 0 until (if (first) 5 else 2)) {
                val u = side + (x - 0.5f) * wide; val v = height(y, 2.6f)
                puff(u + (rnd.nextFloat() - 0.5f) * 0.15f, v + (rnd.nextFloat() - 0.5f) * 0.15f, 2.6f, vx * 5f, vy * -5f + 0.2f, -0.4f, 0.5f, 0.11f, 0.42f)
            }
            if (near < 0.9f) return
        }
        if (first) touch(x, y)
    }
    @Synchronized fun release() { swipeX = -9f }
    /** Hauteur dans la scène d'un point de l'écran, à la profondeur [z]. */
    private fun height(y: Float, z: Float): Float { val d = g.eye[2]; val k = (d - z) / d; val ty = g.eye[1] - d * 0.17f; val up = (0.5f - y) * tall; val c = 1f / sqrt(1f + 0.17f * 0.17f); return ty + z * 0.17f + up * k * c }

    private fun touch(x: Float, y: Float) {
        for (b in balloons.asReversed()) if (b.gone < 0f) {
            val s = g.project(b.x + b.dx, b.y + b.dy, b.z, o)
            if (hypot((x - o[0]) * aspect, y - o[1]) < s * 0.78f * b.size) { b.gone = 0f; burst(b.x + b.dx, b.y + b.dy, b.z, 20, 2.6f, PartyToys.COLORS[b.color]); onEvent(Event.POP); return }
        }
        for (q in gifts) { val s = g.project(q.px, 0.55f * q.size, q.z, o)
            if (hypot((x - o[0]) * aspect, y - o[1]) < s * 0.62f * q.size) { q.hopV = 2.6f; if (q.lid <= 0.02f) { q.lidV = 5.2f; burst(q.px, 0.95f * q.size, q.z, 26, 4.2f, -1) }; onEvent(Event.GIFT); return } }
        val s = g.project(cx, cy + 0.45f, cz, o)
        if (hypot((x - o[0]) * aspect, (y - o[1]) * 1.4f) < s * 0.95f) { cakeV += 2.4f; return }
        g.project(mx, my + 1.3f, mz, o)
        if (hypot((x - o[0]) * aspect, y - o[1]) < s * 1.35f) { mascot.poke((x - o[0]) * aspect / s, (o[1] - y) / s); onEvent(Event.TICKLE) }
    }

    /** On rallume tout, une bougie après l'autre. */
    @Synchronized fun relight() { if (!ready) return; done = false; for ((k, c) in candles.withIndex()) if (!c.lit) { c.lit = true; c.heat = 1f; c.wind = 0f; c.gust = 0f; c.grow = -0.13f * k }; onEvent(Event.LIT) }
    /** Une pluie de confettis pendant [seconds]. */
    @Synchronized fun shower(seconds: Float) { rain = max(rain, seconds) }

    private fun burst(x: Float, y: Float, z: Float, n: Int, force: Float, rgb: Int) = repeat(n) {
        val s = slips[slipAt++ % slips.size]; val a = rnd.nextFloat() * 6.283f; val u = rnd.nextFloat()
        s.x = x; s.y = y; s.z = z; s.vx = cos(a) * force * (0.25f + 0.45f * u); s.vz = sin(a) * force * 0.35f * u; s.vy = force * (0.55f + 0.65f * rnd.nextFloat()); slip(s, if (rgb < 0) PartyToys.COLORS[rnd.nextInt(6)] else rgb)
    }
    private fun slip(s: Slip, rgb: Int) { s.t = rnd.nextFloat() * 6f; s.w = rnd.nextFloat() * 6f; s.vt = (rnd.nextFloat() - 0.5f) * 14f; s.vw = (rnd.nextFloat() - 0.5f) * 9f; s.life = 4.5f; s.rgb = rgb; s.size = 0.048f + 0.03f * rnd.nextFloat() }
    private fun puff(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, force: Float, rgb: Int = 0xFFFFFF) { val p = puffs[puffAt++ % puffs.size]; p.x = x; p.y = y; p.z = z; p.vx = vx; p.vy = vy; p.vz = vz; p.life = life; p.age = 0f; p.size = size; p.force = force; p.rgb = rgb }

    // ------------------------------------------------------------------------------- le temps qui passe
    @Synchronized override fun update(dt: Float) {
        time += dt
        if (entered || (mascotReady && open)) { entered = true; start += dt }
        arrive(start); mascot.update(dt)
        blow(dt)
        val warm = if (candles.isEmpty()) 0f else left / count.toFloat()
        glow += ((if (warm > 0f) 0.45f + 0.55f * warm else 0f) - glow) * (1f - exp(-dt * 3f))
        for ((k, b) in balloons.withIndex()) {
            if (b.gone >= 0f) { b.gone += dt; if (b.gone > 2.6f) { b.gone = -1f; b.grow = 0f; b.dx = 0f; b.dy = -0.5f } }
            else b.grow = min(1f, b.grow + dt * 1.1f)
            val tx = 0.10f * sin(time * 0.7f + k * 1.9f); val ty = 0.07f * sin(time * 0.9f + k * 2.7f)
            b.vx += (9f * (tx - b.dx) - 2.2f * b.vx) * dt; b.vy += (9f * (ty - b.dy) - 2.2f * b.vy) * dt; b.dx += b.vx * dt; b.dy += b.vy * dt
        }
        for (q in gifts) {
            q.hopV -= 11f * dt; q.hop += q.hopV * dt; if (q.hop < 0f) { q.hop = 0f; q.hopV = if (q.hopV < -1.2f) -0.35f * q.hopV else 0f }
            q.lidV -= 9f * dt; q.lid += q.lidV * dt; if (q.lid < 0f) { q.lid = 0f; q.lidV = if (q.lidV < -1.4f) -0.30f * q.lidV else 0f }
        }
        cakeV += (-160f * cakeSquash - 9f * cakeV) * dt; cakeSquash += cakeV * dt
        if (rain > 0f) { rain -= dt; if (rnd.nextFloat() < dt * 34f) { val s = slips[slipAt++ % slips.size]; s.x = (rnd.nextFloat() - 0.5f) * wide * 1.05f; s.z = -1.6f + 3.6f * rnd.nextFloat(); s.y = g.eye[1] - g.eye[2] * 0.17f + tall * 0.56f + 0.2f; s.vx = (rnd.nextFloat() - 0.5f) * 0.6f; s.vy = -0.6f; s.vz = 0f; slip(s, PartyToys.COLORS[rnd.nextInt(6)]); s.life = 7f } }
        val drag = exp(-dt * 2.0f)
        for (s in slips) if (s.life > 0f) {
            s.life -= dt; s.vx *= drag; s.vz *= drag; s.vy = max(-1.15f, s.vy - 5.4f * dt); s.x += (s.vx + 0.35f * sin(s.t * 0.7f)) * dt; s.y += s.vy * dt; s.z += s.vz * dt
            if (s.y < 0.02f) { s.y = 0.02f; s.vy = 0f; s.vx = 0f; s.vz = 0f; s.life = min(s.life, 1.6f) } else { s.t += s.vt * dt; s.w += s.vw * dt }
        }
        for (p in puffs) if (p.age < p.life) { p.age += dt; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.vx *= drag; p.vz *= drag }
    }
    private var entered = false; @Volatile private var mascotReady = false

    /** Elle entre avec le gâteau, le pose devant elle, et recule d'un bond sur sa marche. */
    private fun arrive(t: Float) {
        val from = -(wide * 0.5f + 1.7f); val walk = 2.6f
        if (t < walk) {
            val k = (t / walk); val e = k * (1.55f - 0.55f * k * k * k) / 1f; mx = from * (1f - min(1f, e)); mz = 0.05f; my = 0f
            yaw = 0.95f * (1f - smooth((t - walk + 0.55f) / 0.55f)); mascot.walk = if (k < 0.86f) 1f else (1f - (k - 0.86f) / 0.14f); mascot.carry = 1f
        } else {
            mascot.walk = 0f; yaw = 0f; mx = 0f
            val lay = smooth((t - walk - 0.15f) / 0.55f); mascot.carry = 1f - smooth((t - walk - 0.75f) / 0.35f)
            val back = smooth((t - walk - 1.05f) / 0.45f); mz = 0.05f + (STEP_Z - 0.05f) * back; my = 0.21f * smooth((t - walk - 1.05f) / 0.22f)
            if (lay >= 1f && !laid) { laid = true; cakeV -= 1.6f; onEvent(Event.SET_DOWN) }
            if (!hopped && t > walk + 0.93f) { hopped = true; mascot.act(Mascot.Act.HOP) }
            if (!ready && t > walk + 2.0f) { ready = true; onEvent(Event.READY) }
        }
        if (!laid) {
            val lay = if (t < walk) 0f else smooth((t - walk - 0.15f) / 0.55f); val reach = 1.42f + (CAKE_Z - 0.05f - 1.42f) * lay
            cx = mx + sin(yaw) * reach; cz = mz + cos(yaw) * reach; cy = (0.40f + 0.05f * abs(sin(t * 7.5f)) * mascot.walk) * (1f - lay)
        } else { cx = 0f; cy = 0f; cz = CAKE_Z }
    }

    private fun blow(dt: Float) {
        val b = if (ready) breath.coerceIn(0f, 1f) else 0f; var before = 0
        for (c in candles) {
            c.grow = min(1f, c.grow + dt * 2.6f); c.smoke += dt
            if (!c.lit) { c.wind = 0f; continue }
            // le souffle prend les bougies à peu près l'une après l'autre ; celles de derrière penchent déjà
            val mic = b * max(0.30f, 1.15f - 0.22f * before) * (0.85f + 0.3f * sin(time * 17f + c.phase)); before++
            val w = max(mic, c.gust); c.wind += (w - c.wind) * (1f - exp(-dt * 16f)); c.gust *= exp(-dt * 5.5f)
            if (mic > c.gust) c.side += ((if (c.x >= 0f) 0.55f else -0.55f) - c.side) * dt * 6f
            c.heat = if (c.wind > 0.28f) c.heat - (c.wind - 0.20f) * dt * 4.6f / c.tough else min(1f, c.heat + dt * 0.7f)
            if (c.heat <= 0f && ready) { c.lit = false; c.smoke = 0f; onEvent(Event.OUT) }
        }
        if (b > 0.12f && rnd.nextFloat() < dt * 40f * b) puff((rnd.nextFloat() - 0.5f) * 0.9f, 0.35f + 0.5f * rnd.nextFloat(), 4.6f, (rnd.nextFloat() - 0.5f) * 0.4f, 1.0f, -5.5f, 0.7f, 0.14f, 0.35f)
        for (c in candles) if (!c.lit && c.smoke < 1.3f && rnd.nextFloat() < dt * 16f) puff(cx + c.x, cy + PartyToys.CAKE_TOP + PartyToys.WICK, cz + c.z, (rnd.nextFloat() - 0.5f) * 0.14f, 0.55f, -0.05f, 1.1f, 0.075f, 0.5f * (1f - c.smoke / 1.3f), 0xE8E2F0)
        if (ready && !done && left == 0) { done = true; rain = 6f; burst(-1.1f, 0.3f, 1.2f, 45, 6.2f, -1); burst(1.1f, 0.3f, 1.2f, 45, 6.2f, -1); mascot.act(Mascot.Act.CHEER); onEvent(Event.ALL_OUT) }
    }

    // ------------------------------------------------------------------------------- le dessin
    @Synchronized override fun draw(s: ToySink) {
        val warm = glow; val low = 0.20f * warm
        s.program(ToySink.BACK)
        fun c(n: String, rgb: Int, w: Float) { val k = 1f - low * (if (n == "uTop") 1.35f else 0.8f); s.vec(n, (rgb shr 16 and 255) / 255f * k, (rgb shr 8 and 255) / 255f * k, (rgb and 255) / 255f * k, w) }
        g.project(0f, 0f, -3.2f, o); val horizon = 1f - 2f * o[1]
        c("uTop", 0xA86C93, horizon); c("uMid", 0xF3AFC0, 0.10f); c("uLow", 0xF7B9BE, aspect); c("uFront", 0xE99AAE, 0f)
        g.project(0f, 1.5f, 0f, o); s.vec("uHalo", (2f * o[0] - 1f) * aspect, 1f - 2f * o[1], 1.0f, 0.12f + 0.10f * warm); s.draw(MascotDraw.QUAD)

        // les lumières floues du fond
        sprites.clear(g.vp)
        val ty = g.eye[1] - g.eye[2] * 0.17f
        for (d in dots) sprites.add(ToySprites.BLUR, d[0] * wide * 0.62f, ty - tall * 0.5f + tall * d[1] * 1.12f, -4f, d[2], d[2], intArrayOf(0xFFE2B0, 0xFFC4D6, 0xD9C6FF, 0xFFF1D8)[d[4].toInt()], 0.16f + 0.07f * sin(time * 0.6f + d[3]))
        s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n)

        // les ombres au sol
        s.program(ToySink.DECAL); s.mat("uVP", g.vp)
        g.decal(s, 0f, 0f, STEP_Z + 0.06f, 1.40f, 1.40f, 0.30f, 1.40f, 0x4A1634, 0.38f)
        g.decal(s, cx, 0f, cz + 0.04f, 0.62f, 0.60f, 0.42f, 0.60f, 0x4A1634, 0.42f / (1f + 2.5f * cy))
        for (q in gifts) g.decal(s, q.px, 0f, q.z + 0.04f, 0.42f * q.size, 0.42f * q.size, 0.17f, 0.10f, 0x4A1634, 0.58f / (1f + 2f * q.hop), yaw = q.yaw)
        if (warm > 0.01f) g.decal(s, cx, 0.001f, cz, 0.5f, 0.5f, 1.9f, 0.5f, 0xFF9A3D, 0.22f * warm, add = true)

        g.begin(s, ToySink.TOY); s.vec("uTint", 0.90f, 0.80f, 0.86f, 0.60f * warm)
        val fy = cy + PartyToys.CAKE_TOP + 0.52f; val flick = 1f + 0.05f * sin(time * 11f) + 0.04f * sin(time * 17.3f)
        s.vec("uLampA", cx, fy + 0.1f, cz, 4.4f); s.vec("uLampC", 1f, 0.66f, 0.34f, 0.95f * warm * flick)
        g.at(0f, 0f, STEP_Z); g.toy(s, PartyToys.STEP, PartyToys.STEP_PAL)
        // la guirlande : deux festons, tout en haut
        val n = max(6, (wide * 1.12f / 0.64f).toInt() + (if (aspect < 1f) 2 else 0)).let { it + it % 2 }; val top = ty + tall * 0.5f * 0.99f + 0.46f
        for (k in 0 until n) {
            val u = (k + 0.5f) / n * 2f - 1f; val x = u * wide * 0.56f; val v = if (aspect < 1f) u else (u + 1f) % 1f * 2f - 1f; val sag = 0.62f * (1f - v * v); val slope = 2f * 0.62f * v * (if (aspect < 1f) 1f else 2f) / (wide * 0.56f)
            g.at(x, top - 0.30f - sag, -2.3f, roll = kotlin.math.atan(slope) + 0.05f * sin(time * 1.3f + k), scale = 1.08f, pitch = 0.06f * sin(time * 1.1f + k * 0.8f)); g.toy(s, PartyToys.FLAG, PartyToys.FLAG_PALS[k % 6])
        }
        for (q in gifts) {
            g.at(q.px, q.hop, q.z, q.yaw, q.size, squash = 1f - 0.10f * sin(min(1f, q.hop * 3f) * 3.14f)); g.toy(s, PartyToys.BOX, PartyToys.GIFT_PALS[q.color])
            val r = q.lid; g.at(q.px, q.hop + (0.80f + r) * q.size, q.z, q.yaw + r * 0.5f, q.size, roll = r * 0.28f); g.toy(s, PartyToys.LID, PartyToys.GIFT_PALS[q.color])
        }
        for (b in balloons) if (b.gone < 0f) {
            val e = 1f - (1f - b.grow) * (1f - b.grow) * (1f + 2.2f * b.grow); g.at(b.x + b.dx, b.y + b.dy, b.z, scale = max(0.02f, b.size * e), roll = -b.dx * 0.9f - b.vx * 0.12f); g.toy(s, PartyToys.BALLOON, PartyToys.BALLOON_PALS[b.color])
        }
        // le gâteau et ses bougies
        val sq = 1f + cakeSquash * 0.5f; g.at(cx, cy, cz, yaw * 0.6f, squash = sq); g.toy(s, PartyToys.CAKE, PartyToys.CAKE_PAL)
        for (q in candles) { g.at(cx + q.x, cy + (PartyToys.CAKE_TOP - 0.03f) * sq, cz + q.z, q.phase, roll = 0.04f * sin(q.phase * 3f)); g.toy(s, PartyToys.CANDLE, PartyToys.CANDLE_PALS[q.color]) }

        mascotReady = s.ready(mascot, fine) && s.has(PartyToys.CAKE) && s.has(PartyToys.CANDLE) && s.has(PartyToys.STEP)
        g.mascot(s, mascot, mx, my, mz, yaw, 1f, fine, 0xB890B4, 0.55f * warm, cx, fy + 0.1f, cz, 4.4f, 0xFFA957, 0.85f * warm * flick)

        // ce qui brille et ce qui vole
        sprites.clear(g.vp)
        for (b in balloons) if (b.gone < 0f && b.grow > 0.5f) sprites.add(ToySprites.CONFETTI, b.x + b.dx * 0.6f, b.y + b.dy - (0.80f + 0.75f) * b.size, b.z, 0.011f, 0.75f * b.size, 0xFFF4F4, 0.75f, turn = -b.dx * 0.5f, p = 1f)
        for (p in slips) if (p.life > 0f) sprites.paper(p.x, p.y, p.z, p.size * 1.35f, p.size, p.t, p.w, p.rgb, min(1f, p.life * 1.5f))
        for (q in candles) if (q.lit && q.grow > 0f) {
            val k = q.grow * (0.62f + 0.38f * q.heat) * (1f - 0.35f * min(1f, q.wind)); val x = cx + q.x; val y = cy + (PartyToys.CAKE_TOP - 0.03f) * sq + PartyToys.WICK - 0.04f; val z = cz + q.z
            val f = 1f + 0.10f * sin(time * 13f + q.phase * 5f); sprites.add(ToySprites.GLOW, x, y + 0.10f, z + 0.02f, 0.42f * k, 0.42f * k, 0xFF9C3A, 0.42f * k * f)
            sprites.add(ToySprites.FLAME, x + q.side * q.wind * 0.02f, y + 0.135f * k * f, z + 0.03f, 0.085f * k * (1f + 0.25f * q.wind), 0.150f * k * f, 0xFFFFFF, 1f, p = time + q.phase, lean = q.side * min(1f, q.wind) * 0.17f)
        }
        for (p in puffs) if (p.age < p.life) { val k = p.age / p.life; val r = p.size * (0.7f + 1.7f * k); sprites.add(ToySprites.SMOKE, p.x, p.y, p.z, r, r, p.rgb, p.force * (1f - k) * min(1f, k * 8f), p = p.x * 9f + time) }
        s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n)
    }

    companion object { const val CAKE_Z = 1.55f; const val STEP_Z = -0.75f }
}
