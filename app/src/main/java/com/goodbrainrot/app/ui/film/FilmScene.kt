package com.goodbrainrot.app.ui.film

import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToyDraw
import com.goodbrainrot.app.ui.clay.ToyScene
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.ToySprites
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Une trajectoire : des points datés (temps, x, y, z), reliés sans à-coup. */
internal class Track(private vararg val k: Float) {
    private val n = k.size / 4
    fun at(t: Float, o: FloatArray) {
        if (t <= k[0]) { for (c in 0..2) o[c] = k[1 + c]; return }
        if (t >= k[(n - 1) * 4]) { for (c in 0..2) o[c] = k[(n - 1) * 4 + 1 + c]; return }
        var i = 0; while (t > k[(i + 1) * 4]) i++
        val t0 = k[i * 4]; val h = k[(i + 1) * 4] - t0; val u = (t - t0) / h; val u2 = u * u; val u3 = u2 * u
        for (c in 0..2) { val a = k[i * 4 + 1 + c]; val b = k[(i + 1) * 4 + 1 + c]
            o[c] = (2 * u3 - 3 * u2 + 1) * a + (u3 - 2 * u2 + u) * h * slope(i, c) + (3 * u2 - 2 * u3) * b + (u3 - u2) * h * slope(i + 1, c) }
    }
    private fun slope(i: Int, c: Int): Float { val a = max(0, i - 1); val b = min(n - 1, i + 1); return (k[b * 4 + 1 + c] - k[a * 4 + 1 + c]) / (k[b * 4] - k[a * 4]) }
}

/** Un monde traversé : son décor, le vol de la fusée et celui de la caméra. */
internal abstract class FilmSet(protected val f: FilmScene) {
    /** Sa durée, à son propre pas ; [pace] : combien il va plus vite que l'horloge. */
    abstract val seconds: Float
    open val pace: Float get() = 1.15f
    /** Les jouets sans lesquels on ne montre pas ce monde ; les autres apparaissent s'ils sont prêts. */
    abstract val toys: List<Toy>
    protected val g get() = f.g
    protected val o = FloatArray(6)
    open fun enter() {}
    abstract fun rocket(u: Float, o: FloatArray)
    abstract fun view(u: Float, eye: FloatArray, aim: FloatArray)
    /** Ce qui arrive entre [a] et [b] : sons, gestes. */
    open fun beat(a: Float, b: Float) {}
    abstract fun draw(s: ToySink, u: Float)
    /** Lueurs et poussières de ce monde. */
    open fun shine(u: Float) {}
    /** Direction du nez quand la fusée ne bouge pas. */
    open val rest: Float get() = 0f
    /** Sur un écran étroit, la caméra glisse de côté avec la fusée : de quelle part de son écart. */
    open val follow: Float get() = 0.62f
    /** Se pose-t-elle ? De 0 (elle suit son vol) à 1 (à plat, le nez vers [rest]). */
    open fun settle(u: Float) = 0f
    protected fun rgb(s: ToySink, n: String, c: Int, w: Float = 0f) = s.vec(n, (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, w)
    /** Le ciel et le sol lointains, fondus l'un dans l'autre à l'horizon. */
    protected fun sky(s: ToySink, top: Int, mid: Int, low: Int, front: Int, ground: Float, soft: Float, hx: Float, hy: Float, hz: Float, size: Float, force: Float) {
        s.program(ToySink.BACK); g.project(f.cam[0], ground, f.cam[2] - 60f, o); val h = 1f - 2f * o[1]
        rgb(s, "uTop", top, h); rgb(s, "uMid", mid, soft); rgb(s, "uLow", low, f.aspect); rgb(s, "uFront", front)
        g.project(hx, hy, hz, o); s.vec("uHalo", (2f * o[0] - 1f) * f.aspect, 1f - 2f * o[1], size, force); s.draw(MascotDraw.QUAD)
    }
    protected fun put(s: ToySink, t: Toy, p: FloatArray, x: Float, y: Float, z: Float, yaw: Float = 0f, scale: Float = 1f, roll: Float = 0f, pitch: Float = 0f, squash: Float = 1f) { g.at(x, y, z, yaw, scale, roll, pitch, squash); g.toy(s, t, p) }
    protected fun decals(s: ToySink) { s.program(ToySink.DECAL); s.mat("uVP", g.vp) }
    protected fun rand(k: Int): Float { val v = sin(k * 127.1f + 311.7f) * 43758.547f; return v - kotlin.math.floor(v) }
    protected fun passed(at: Float, a: Float, b: Float) = a < at && b >= at
}

/**
 * Le film d'ouverture : BrainRot, dans sa petite fusée, traverse les mondes de l'appli, puis sort de l'écran. Tout est
 * dessiné en direct. Entre deux mondes, un nuage : derrière lui, on change le décor. Si l'appareil peine, ou si un monde
 * n'est pas prêt après un court vol dans les nuages, il est sauté : le film est plus court, jamais saccadé.
 */
internal class FilmScene(val mascot: Mascot, seed: Int = 3) : ToyScene {
    enum class Cue { START, WAVE, IGNITE, TAKE_OFF, CLOUD, ISLAND, ROAD, COIN, ARENA, BOOK, HOUSE, OUT, LAND, HELLO, END }
    /** Appelé depuis le fil du dessin. */
    @Volatile var onCue: (Cue) -> Unit = {}
    /** L'appareil suit-il ? (0 : très bien … 3 : à peine) */
    @Volatile var strain: () -> Int = { 0 }

    val g = ToyDraw(); val sprites = ToySprites(420); val cam = FloatArray(3); private val aim = FloatArray(3)
    var aspect = 0.5f; private set
    private var points = 1000; var time = 0f; private set
    private val rnd = kotlin.random.Random(seed)

    private val garden = GardenSet(this); private val island = IslandSet(this); private val road = RoadSet(this); private val arena = ArenaSet(this); private val book = BookSet(this)
    val home = HomeSet(this)
    private val all = listOf(garden, island, road, arena, book, home)
    /** Ceux qu'on garde quand l'appareil peine. */
    private val few = listOf(garden, island, home)
    /** Et quand il n'en peut vraiment plus : le départ et l'arrivée. */
    private val least = listOf(garden, home)
    private val needs = listOf(garden, home, island, road, arena, book)
    private var set: FilmSet = garden; private var u = 0f; private var since = 9f
    var started = false; private set
    /** Part récente des images arrivées bien trop tard. */
    private var late = 0f
    private var over = false; private var asked = false
    /** Entre deux mondes (et au début), on vole dans les nuages tant que le suivant se modèle : depuis combien de temps, vers où, et ce qu'il reste de patience. */
    private var clouds = true; private var drift = 0f; private var leaving = -1f; private var goal: FilmSet = garden; private var hold = HOLD
    private var ready: (Toy) -> Boolean = { false }; private var bodyReady = false

    // la fusée
    val pos = FloatArray(3); private val a3 = FloatArray(3); private val b3 = FloatArray(3)
    var yaw = 0f; var pitch = 0f; var roll = 0f; var speed = 0f; private var turn = 0f
    /** Force du feu, de 0 à 1 ; la mascotte est-elle à bord ? */
    var fire = 0f; var aboard = true; var parked = false
    private val nozzle = FloatArray(3); private var owed = 0f

    /** Une poussière : fumée, étincelle, papier, rond de lumière. */
    private class Bit { var kind = 0; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var age = 9f; var life = 0f; var size = 0f; var grow = 0f; var rgb = 0; var force = 0f; var pull = 0f; var t = 0f; var w = 0f }
    private val bits = Array(240) { Bit() }; private var bitAt = 0
    fun bit(kind: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, rgb: Int, force: Float, grow: Float = 0f, pull: Float = 0f) {
        val b = bits[bitAt++ % bits.size]; b.kind = kind; b.x = x; b.y = y; b.z = z; b.vx = vx; b.vy = vy; b.vz = vz; b.age = 0f; b.life = life; b.size = size; b.rgb = rgb; b.force = force; b.grow = grow; b.pull = pull; b.t = r1() * 6f; b.w = r1() * 6f
    }
    fun r1() = rnd.nextFloat() * 2f - 1f
    fun confetti(x: Float, y: Float, z: Float, n: Int, force: Float) = repeat(n) { bit(ToySprites.CONFETTI, x, y, z, r1() * force, force * (0.5f + 0.8f * rnd.nextFloat()), r1() * force, 3.2f, 0.075f + 0.04f * rnd.nextFloat(), COLORS[rnd.nextInt(COLORS.size)], 1f, pull = 5f) }
    fun sparkle(x: Float, y: Float, z: Float, n: Int, force: Float, rgb: Int = 0xFFF1B0) = repeat(n) { bit(ToySprites.SPARK, x, y, z, r1() * force, r1() * force, r1() * force, 0.5f + 0.7f * rnd.nextFloat(), 0.20f + 0.16f * rnd.nextFloat(), rgb, 0.95f) }
    fun cue(c: Cue) = onCue(c)

    @Synchronized override fun shape(aspect: Float, height: Int) { this.aspect = aspect; points = height; home.fit(aspect) }

    @Synchronized override fun update(dt: Float) {
        time += dt; mascot.update(dt); if (over) return
        if (started && !clouds) late += ((if (dt >= SLOW) 1f else 0f) - late) * min(1f, dt * 1.2f)
        if (clouds) { drift += dt
            if (leaving >= 0f) { leaving += dt; if (leaving >= FADE) arrive() }
            else if (started) { hold -= dt; next() }
            else if (bodyReady && ok(garden) && ok(home)) leaving = 0f
            else if (drift > PATIENCE) finish()
            return
        }
        val before = u; u += dt * set.pace; since += dt; set.beat(before, u)
        if (u >= set.seconds) { next(); if (over) return }
        fly(dt); dust(dt)
        set.view(u, cam, aim)
        lens()
    }
    private fun finish() { over = true; cue(Cue.END) }
    private fun ok(e: FilmSet) = e.toys.all(ready)
    private fun next() {
        if (set === home) { finish(); return }
        val plan = if (late > 0.6f) least else if (strain() >= 2) few else all; val rest = all.drop(all.indexOf(set) + 1).filter { it in plan }
        val then = if (ok(rest.first())) rest.first() else if (hold > 0f) null else rest.firstOrNull { ok(it) }
        if (then != null) { goal = then; if (clouds) leaving = 0f else arrive() }
        else if (hold <= 0f) finish()
        else if (!clouds) { clouds = true; drift = 0f; leaving = -1f }
    }
    private fun arrive() {
        clouds = false; leaving = -1f; for (b in bits) b.age = 9f
        set = goal; u = 0f; since = 0f; set.enter(); snap(); if (!started) { started = true; cue(Cue.START) }
    }
    /** L'objectif : ce qu'on voit au milieu reste le même sur tous les écrans ; un écran étroit en montre plus en haut et en bas. */
    private fun lens() {
        val side = (pos[0] - aim[0]) * set.follow * smooth((1.25f - aspect) / 0.7f); cam[0] += side; aim[0] += side
        val t = FIELD / min(1f, aspect); val fov = 2f * kotlin.math.atan(t); for (k in 0..2) g.eye[k] = cam[k]
        MascotDraw.camera(g.vp, fov, aspect, cam[0], cam[1], cam[2], aim[0], aim[1], aim[2], near = 0.35f, far = 130f)
        val dx = pos[0] - cam[0]; val dy = pos[1] - cam[1]; val dz = pos[2] - cam[2]; g.px = max(1f, sqrt(dx * dx + dy * dy + dz * dz)) * 2f * t / points * 1.2f
    }

    // ------------------------------------------------------------------------------- le vol
    private fun heading(o: FloatArray): Float {
        set.rocket(max(0f, u - 0.02f), a3); set.rocket(u + 0.02f, b3); val vx = (b3[0] - a3[0]) / 0.04f; val vy = (b3[1] - a3[1]) / 0.04f; val vz = (b3[2] - a3[2]) / 0.04f
        val v = sqrt(vx * vx + vy * vy + vz * vz); val k = smooth((v - 0.5f) / 1.5f) * (1f - set.settle(u)); val flat = sqrt(vx * vx + vz * vz)
        o[0] = if (flat > 0.05f) mixAngle(set.rest, atan2(vx, vz), k) else set.rest; o[1] = (-atan2(vy, max(0.6f, flat))).coerceIn(-DIVE, DIVE) * k; return v
    }
    private fun mixAngle(a: Float, b: Float, k: Float) = a + wrap(b - a) * k
    private fun wrap(a: Float): Float { var x = a; while (x > PI) x -= 2f * PI.toFloat(); while (x < -PI) x += 2f * PI.toFloat(); return x }
    private val h2 = FloatArray(3)
    private fun snap() { set.rocket(u, pos); speed = heading(h2); yaw = h2[0]; pitch = h2[1]; roll = 0f; turn = 0f; set.view(u, cam, aim); lens(); owed = 0f }
    private fun fly(dt: Float) {
        set.rocket(u, pos); speed = heading(h2); if (parked) return
        val d = wrap(h2[0] - yaw); val step = d * (1f - exp(-dt * 11f)); yaw += step; turn += (step / max(dt, 0.001f) - turn) * (1f - exp(-dt * 6f)); pitch += (h2[1] - pitch) * (1f - exp(-dt * 11f))
        roll = (-turn * 0.26f).coerceIn(-0.85f, 0.85f) * (1f - set.settle(u)) + 0.05f * sin(time * 2.1f) * fire
        // la fumée derrière elle, à pas réguliers
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); nozzle[0] = pos[0] - sy * cp * 1.75f; nozzle[1] = pos[1] + sin(pitch) * 1.75f; nozzle[2] = pos[2] - cy * cp * 1.75f
        owed += dt * fire * (9f + speed * 1.7f)
        while (owed > 1f) { owed -= 1f; val back = min(3f, speed * 0.3f)
            bit(ToySprites.SMOKE, nozzle[0] + r1() * 0.08f, nozzle[1] + r1() * 0.08f, nozzle[2] + r1() * 0.08f, -sy * cp * back + r1() * 0.25f, sin(pitch) * back + r1() * 0.25f, -cy * cp * back + r1() * 0.25f, 0.9f + 0.4f * rnd.nextFloat(), 0.30f, if (bitAt % 3 == 0) 0xFFE9D8 else 0xFFFFFF, 0.62f, grow = 1.7f)
            if (bitAt % 4 == 0) bit(ToySprites.SPARK, nozzle[0], nozzle[1], nozzle[2], r1() * 1.2f, r1() * 1.2f, r1() * 1.2f, 0.7f, 0.22f, 0xFFD36A, 0.9f) }
    }
    private fun dust(dt: Float) { val drag = exp(-dt * 1.6f)
        for (b in bits) if (b.age < b.life) { b.age += dt; b.vx *= drag; b.vz *= drag; b.vy = if (b.pull > 0f) max(-1.6f, b.vy - b.pull * dt) else b.vy * drag; b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt; b.t += dt * 6f; b.w += dt * 3.4f } }

    // ------------------------------------------------------------------------------- le dessin
    @Synchronized override fun draw(s: ToySink) {
        ready = { s.has(it) }; bodyReady = s.ready(mascot, false)
        // tout est demandé d'emblée, dans l'ordre où l'on en aura besoin : le jardin et la fin d'abord
        if (!asked) { asked = true; s.has(FilmToys.CLOUD); for (e in needs) for (t in e.toys) s.has(t) }
        if (clouds) { waiting(s); return }
        set.draw(s, u)
        if (set !== home) { craft(s); glitter(s) { true } }
        veil(s)
    }
    /** En attendant que le monde suivant soit modelé : on vole dans les nuages. */
    private fun waiting(s: ToySink) {
        s.program(ToySink.BACK); s.vec("uTop", 0.49f, 0.78f, 0.97f, -0.4f); s.vec("uMid", 0.87f, 0.95f, 1f, 0.5f); s.vec("uLow", 0.90f, 0.96f, 1f, aspect); s.vec("uFront", 1f, 0.93f, 0.95f); s.vec("uHalo", 0f, 0.1f, 1f, 0.06f); s.draw(MascotDraw.QUAD)
        pos.fill(0f); cam[0] = 0f; cam[1] = 0f; cam[2] = 0f; aim[0] = 0f; aim[1] = 0f; aim[2] = -1f; lens(); sprites.clear(g.vp)
        // de gros nuages ronds qui viennent vers nous, autour de l'axe du vol
        if (ready(FilmToys.CLOUD)) { g.begin(s, ToySink.TOY); s.vec("uTint", 1.10f, 1.10f, 1.05f, 1f)
            for (k in 0 until 14) { val z = -34f + (k * 9.7f + time * 11f) % 34f; val a = k * 2.4f; val d = 2.6f + 3.6f * rand01(k); g.at(d * cos(a) * max(1f, aspect * 0.8f), d * sin(a) * max(1f, 0.8f / aspect) - 0.4f, z, k * 0.9f, (0.9f + 0.7f * rand01(k + 40)) * smooth((z + 34f) / 7f)); g.toy(s, FilmToys.CLOUD, if (k % 3 == 1) FilmToys.CLOUD_PINK else FilmToys.CLOUD_PAL) } }
        val white = if (leaving >= 0f) min(1f, leaving / FADE) else if (started) max(0f, 1f - drift / FADE) else 0f
        if (white > 0f) { val h = 0.9f * FIELD / min(1f, aspect); sprites.add(ToySprites.CONFETTI, 0f, 0f, -0.9f, h * max(1f, aspect) * 1.2f, h * 1.2f, 0xFBFCFF, white, p = 1f) }
        flush(s)
    }
    fun flush(s: ToySink) { s.program(ToySink.SPRITE); s.mat("uVP", g.vp); s.sprites(sprites.v, sprites.n) }

    /** La fusée, son feu, et la mascotte dedans. [k] : leur taille. */
    fun craft(s: ToySink, k: Float = 1f) {
        g.begin(s, ToySink.TOY); val shake = 0.012f * fire * sin(time * 71f)
        if (fire > 0.02f) { val q = 0.82f + 0.12f * sin(time * 43f) + 0.08f * sin(time * 67f); val l = fire * q * (0.75f + 0.5f * min(1f, speed / 9f))
            ride(-1.32f, 1.00f * l * k, shake); g.toy(s, FilmToys.FLAME, FilmToys.FLAME_IN)
            ride(-1.30f, 1.42f * l * k, shake); s.vec("uAlpha", 0.72f); g.toy(s, FilmToys.FLAME, FilmToys.FLAME_OUT); s.vec("uAlpha", 1f) }
        g.at(pos[0], pos[1] + shake, pos[2], yaw, k, roll, pitch); g.toy(s, FilmToys.ROCKET, FilmToys.ROCKET_PAL)
        if (!aboard) return
        // elle regarde l'enfant autant qu'elle peut
        val to = wrap(atan2(cam[0] - pos[0], cam[2] - pos[2]) - yaw); val face = (to * 0.85f).coerceIn(-1.5f, 1.5f)
        g.aboard(s, mascot, FilmToys.SEAT_Y - 0.10f, FilmToys.SEAT_Z, face, RIDER, true)
    }
    private fun ride(z: Float, size: Float, shake: Float) { val cp = cos(pitch); g.at(pos[0] + sin(yaw) * cp * z, pos[1] + shake - sin(pitch) * z, pos[2] + cos(yaw) * cp * z, yaw, size, roll, pitch) }
    /** Les poussières que [keep] garde, d'après leur profondeur. */
    inline fun glitter(s: ToySink, keep: (Float) -> Boolean) {
        sprites.clear(g.vp); set0().shine(clock())
        for (k in 0 until count()) if (keep(depth(k))) show(k)
        if (fire > 0.05f && keep(pos[2])) lamp()
        flush(s)
    }
    fun set0() = set; fun clock() = u; fun count() = bits.size; fun depth(k: Int) = bits[k].z
    fun lamp() = sprites.add(ToySprites.GLOW, nozzle[0], nozzle[1], nozzle[2], 1.15f, 1.15f, 0xFF9A3C, 0.55f * fire)
    fun show(i: Int) { val b = bits[i]; if (b.age >= b.life) return; val k = b.age / b.life; val a = b.force * min(1f, k * 9f) * min(1f, (1f - k) * 2.2f); val r = b.size * (1f + b.grow * k)
        if (b.kind == ToySprites.CONFETTI) sprites.paper(b.x, b.y, b.z, r * 1.3f, r, b.t, b.w, b.rgb, min(1f, (1f - k) * 4f)) else sprites.add(b.kind, b.x, b.y, b.z, r, r, b.rgb, a, p = b.x * 3f + b.t) }

    /** Le nuage entre deux mondes : il grossit, couvre tout, se déchire. */
    private fun veil(s: ToySink) {
        val out = (set.seconds - u) / set.pace; val k = if (set !== home && out < VEIL) 1f - out / VEIL else if (since < VEIL * 1.25f) 1f - since / (VEIL * 1.25f) else return
        val inn = since < VEIL * 1.25f
        val fx = aim[0] - cam[0]; val fy = aim[1] - cam[1]; val fz = aim[2] - cam[2]; val l = 1f / sqrt(fx * fx + fy * fy + fz * fz); val d = 1.2f; val cx = cam[0] + fx * l * d; val cy = cam[1] + fy * l * d; val cz = cam[2] + fz * l * d
        val h = d * FIELD / min(1f, aspect); val w = h * aspect
        val rl = 1f / sqrt(fx * fx + fz * fz); val rx = -fz * rl; val rz = fx * rl; val ux = -rz * fy * l; val uy = (rz * fx - rx * fz) * l; val uz = rx * fy * l
        sprites.clear(g.vp)
        fun at(px: Float, py: Float, r: Float, rgb: Int, a: Float, p: Float) = sprites.add(ToySprites.SMOKE, cx + rx * px + ux * py, cy + uy * py, cz + rz * px + uz * py, r, r * 0.86f, rgb, a, p = p)
        val m = max(w, h)
        for (q in 0 until 34) { val a = q * 2.39996f; val e = sqrt((q + 0.5f) / 34f); val open = if (inn) 1.25f * (1f - k) else 0.95f * (1f - k)
            at(cos(a) * w * (e * 1.05f + open), sin(a) * h * (e * 1.05f + open), m * (0.34f + 0.42f * k) * (0.8f + 0.4f * rand01(q)), if (q % 4 == 0) 0xDDEBFF else if (q % 4 == 1) 0xFFE9F0 else 0xFFFFFF, min(1f, k * 1.9f), q * 1.3f) }
        val full = smooth((k - 0.62f) / 0.30f); sprites.add(ToySprites.CONFETTI, cam[0] + fx * l * 0.9f, cam[1] + fy * l * 0.9f, cam[2] + fz * l * 0.9f, w * 1.1f, h * 1.1f, 0xFBFCFF, full, p = 1f)
        flush(s)
    }
    private fun rand01(k: Int): Float { val v = sin(k * 12.9898f) * 43758.547f; return v - kotlin.math.floor(v) }

    companion object {
        /** Demi-champ de vision (tangente), dans le petit côté de l'écran. */
        const val FIELD = 0.315f; const val RIDER = 0.58f; const val VEIL = 0.34f
        /** On n'attend pas plus longtemps que tout soit prêt : l'enfant passe à la suite. [HOLD] : l'attente entre deux mondes, pour tout le film. */
        private const val PATIENCE = 9f; private const val HOLD = 3f; private const val FADE = 0.22f
        /** Une image qui a mis plus longtemps que cela : moins de vingt par seconde (la vue ne compte jamais plus de 0,05 s). */
        private const val SLOW = 0.049f
        /** Même en plein piqué, on la voit de côté et non de dessus. */
        private const val DIVE = 0.75f
        val COLORS = intArrayOf(0xFF6B8B, 0xFFA24A, 0xFFD23F, 0x5ED3A0, 0x58B4FF, 0xB486FF)
        /** Tous les jouets du film, dans l'ordre où il faut les modeler : d'abord ce qui ne peut pas manquer. */
        fun prewarm() { com.goodbrainrot.app.ui.mascot.MascotMeshes.prewarm(); val s = FilmScene(Mascot(1)); for (e in s.needs) for (t in e.toys) com.goodbrainrot.app.ui.clay.ToyMeshes.has(t) }
    }
}
