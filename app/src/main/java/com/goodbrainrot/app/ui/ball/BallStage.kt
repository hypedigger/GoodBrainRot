package com.goodbrainrot.app.ui.ball

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// La boule qui ramasse tout — la mise en scène : caméra, démonstration derrière le menu, plongée du début (de la tour jusqu'à
// la bille), et les trois fins où la boule devient une planète, un bonhomme de neige ou un feu d'artifice.
// Tout tourne sur le fil de rendu ; l'écran ne fait que poser le doigt et lire les nouvelles (BallSim.poll).
// ===========================================================================

/** Une ville prête à dessiner : les règles et le sol. */
internal class BallScene(val sim: BallSim, val show: Boolean, val ticket: Int = 0) : ToyGround(sim.town) { val town = sim.town }

/** Le sol d'un lieu : son plan en image (distances aux bords), et le relief autour. */
internal open class ToyGround(town: ToyPlan) {
    val span = 2f * (town.radius + 6f)
    val map: ByteBuffer
    val ground: FloatBuffer; val groundIx: ShortBuffer; val groundCount: Int

    init {
        val n = MAP; val px = ByteArray(n * n * 4)
        // (trois bandes à la fois : la ville s'ouvre plus vite)
        val jobs = (0 until 3).map { k -> Thread { for (j in n * k / 3 until n * (k + 1) / 3) for (i in 0 until n) {
            val x = ((i + 0.5f) / n - 0.5f) * span; val z = ((j + 0.5f) / n - 0.5f) * span; val o = (j * n + i) * 4
            fun e(d: Float) = ((d / 8f + 0.5f).coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
            px[o] = e(town.road(x, z)); px[o + 1] = e(town.pave(x, z)); px[o + 2] = e(town.spot(x, z)); px[o + 3] = e(town.soil(x, z))
        } }.apply { start() } }
        jobs.forEach { it.join() }
        map = ByteBuffer.allocateDirect(px.size).order(ByteOrder.nativeOrder()); map.put(px).position(0)
        // le sol : un disque plat, puis des collines
        val seg = 96; val rings = floatArrayOf(0f, town.radius * 0.5f, town.radius) + FloatArray(17) { town.radius + 1f + 190f * (it + 1) * (it + 6) / (17f * 22f) }
        val v = FloatArray(rings.size * (seg + 1) * 6); var o = 0
        for (r in rings) for (j in 0..seg) {
            val a = j * TWO_PI / seg; val x = cos(a) * r; val z = sin(a) * r; val e = 0.7f
            val dx = (town.height(x + e, z) - town.height(x - e, z)) / (2f * e); val dz = (town.height(x, z + e) - town.height(x, z - e)) / (2f * e); val l = 1f / sqrt(1f + dx * dx + dz * dz)
            v[o++] = x; v[o++] = town.height(x, z); v[o++] = z; v[o++] = -dx * l; v[o++] = l; v[o++] = -dz * l
        }
        ground = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); ground.put(v).position(0)
        val ix = ShortArray((rings.size - 1) * seg * 6); o = 0
        for (i in 0 until rings.size - 1) for (j in 0 until seg) { val a = i * (seg + 1) + j; val b = a + seg + 1; for (k in intArrayOf(a, a + 1, b + 1, a, b + 1, b)) ix[o++] = k.toShort() }
        groundCount = ix.size; groundIx = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); groundIx.put(ix).position(0)
    }
    companion object { const val MAP = 512 }
}

internal class BallStage {
    enum class Mode { SHOW, INTRO, PLAY, FINALE }

    @Volatile var pending: BallScene? = null
    @Volatile var scene: BallScene? = null; private set
    @Volatile var mode = Mode.SHOW; private set
    /** Temps dans le mode en cours (s). */
    @Volatile var t = 0f; private set
    @Volatile var paused = false
    @Volatile var broken = false; private set
    val fx = BallFx()
    var clock = 0f

    // ---- doigt (pixels de la vue ; < 0 : levé)
    @Volatile private var fx0 = -1f; @Volatile private var fy0 = -1f
    fun touch(x: Float, y: Float) { fx0 = x; fy0 = y; if (mode == Mode.INTRO && t > 0.4f) hurry = true }
    fun release() { fx0 = -1f }
    @Volatile private var hurry = false
    /** Où est la boule à l'écran (pixels) et son rayon, pour le doigt et les effets de l'écran. */
    @Volatile var ballSX = 0f; @Volatile var ballSY = 0f

    // ---- ce que le rendu dessine
    val eye = FloatArray(3); val look = FloatArray(3); var fov = 45f; var w = 1f; var h = 1f
    val at = FloatArray(3); var rad = 1f; val q = floatArrayOf(0f, 0f, 0f, 1f); var squash = 0f; var showBall = true
    var planet = 0f; var snow = 0f; var space = 0f; var white = 0f; var showTown = true
    /** Boules supplémentaires du bonhomme de neige : x, y, z, rayon, écrasement. */
    val extra = FloatArray(10); var extras = 0
    /** Accessoires de fin : (genre, x, y, z, échelle, quaternion x, y, z, w, teinte). */
    class Prop(val kind: BallKind) { val p = FloatArray(3); var s = 0f; val q = floatArrayOf(0f, 0f, 0f, 1f); var tint = 0xFFFFFF }
    val props = ArrayList<Prop>()
    /** Feu d'artifice : temps depuis l'éclatement, les objets collés s'envolent (< 0 : pas encore). */
    var burst = -1f
    var focusK = 1f
    /** Secondes depuis le dernier palier de taille : la boule gonfle, la caméra recule, le sol saute en vague. */
    var grown = 9f; private set
    @Volatile private var growing = false
    fun grow() { growing = true }
    /** Pendant les fins, ce qui est très gros rapetisse un peu : on voit la planète, ou le bonhomme, dessous. */
    var tidy = 0f

    private var camR = 0.3f; private var camYaw = 0f; private var dustT = 0f; private var showYaw = 0f; private var hintT = 0f; private var last = 0f; private var landed = 0; private var shellT = 0f; private var goal = -1; private var goalT = 0f
    private val p0 = FloatArray(3); private val e0 = FloatArray(3)

    /** Prépare la ville [town] sur un fil à part, puis la montre : une ville neuve à chaque fois. */
    fun open(town: Int, show: Boolean, questMax: Int = 5, race: Boolean = false) {
        val token = ++ticket
        Thread({
            try {
                val t0 = System.nanoTime(); val seed = (t0 / 1000 and 0xFFFFFF).toInt(); val tw = BallTown.of(town, seed); val sim = BallSim(tw, questMax, seed, race)
                if (show) { sim.r = 2.4f; sim.rv = 2.4f; sim.x = tw.showX; sim.z = tw.showZ; while (sim.step < tw.steps.size && sim.r >= BallKinds.ALL[tw.steps[sim.step]].need) sim.step++ }
                val s = BallScene(sim, show, token); if (token == ticket) pending = s
                Log.i("Ball", "town $town seed $seed ready in ${(System.nanoTime() - t0) / 1_000_000} ms, ${sim.o.n} objects")
            } catch (e: Throwable) { Log.e("Ball", "town", e); broken = true }
        }, "ball-town").apply { priority = Thread.NORM_PRIORITY - 1; start() }
    }
    @Volatile private var ticket = 0
    /** La ville demandée en dernier est celle qu'on voit. */
    val fresh: Boolean get() = scene?.ticket == ticket

    fun adopt(): Boolean {
        val s = pending ?: return false; pending = null; scene = s; mode = if (s.show) Mode.SHOW else Mode.INTRO; t = 0f; fx.clear(); props.clear(); extras = 0; hurry = false; fx0 = -1f
        planet = 0f; snow = 0f; space = 0f; white = 0f; showTown = true; showBall = true; burst = -1f; tidy = 0f; landed = 0; goal = -1
        camR = s.sim.rv; camYaw = s.sim.yaw; focusK = 1f; grown = 9f; growing = false
        return true
    }

    fun step(dt0: Float) {
        val s = scene ?: return; val sim = s.sim
        val dt = if (paused) 0f else dt0
        clock += dt; t += dt; grown += dt
        if (growing) { growing = false; grown = 0f; white = 0.30f; fx.grow(sim.x, sim.y, sim.z, sim.rv) }
        if (mode == Mode.PLAY) white = max(0f, white - dt * 0.9f)
        when (mode) {
            Mode.SHOW -> { pilot(sim, dt); run(sim, dt); if ((sim.done || sim.r > 7f || t > 70f) && pending == null && last != -7f) { last = -7f; open(s.town.index, true) } else if (last == -7f && t < 1f) last = 0f }
            Mode.INTRO -> { sim.inX = 0f; sim.inY = 0f; if (hurry) t += dt * 3f; if (t >= INTRO_T) { mode = Mode.PLAY; t = 0f } }
            Mode.PLAY -> { steer(sim); run(sim, dt); if (sim.done) begin(sim) }
            Mode.FINALE -> finale(s, dt)
        }
        if (mode != Mode.FINALE) { at[0] = sim.x; at[1] = sim.y; at[2] = sim.z; rad = sim.rv; for (i in 0..3) q[i] = sim.q[i]; squash = (sim.squash * 0.12f).coerceIn(-0.16f, 0.16f); if (grown < 2f) swell(); camera(sim, dt) }
        fx.step(dt)
    }

    /** Palier de taille : la boule gonfle d'un coup, puis tremble comme une gelée. */
    private fun swell() {
        val k = 0.20f * bell(0f, 0.55f); at[1] += rad * k; rad *= 1f + k
        if (grown > 0.4f) { val u = grown - 0.4f; squash += -0.15f * exp(-u * 4f) * cos(u * 19f) }
    }
    /** 0, puis 1, puis 0, entre [a] et [b] secondes après le palier. */
    private fun bell(a: Float, b: Float): Float { val k = (grown - a) / (b - a); return if (k <= 0f || k >= 1f) 0f else sin(k * PI_F).let { it * it } }

    private fun run(sim: BallSim, dt: Float) {
        var left = dt; while (left > 1e-4f) { val d = min(left, 1f / 50f); sim.step(d); left -= d }
        // poussière du chemin
        val sp = sqrt(sim.vx * sim.vx + sim.vz * sim.vz); dustT -= dt
        if (dustT <= 0f && sp > 0.4f * BallSim.speed(sim.rv)) { dustT = 0.07f; fx.dust(sim.x - sim.vx / sp * sim.rv * 0.6f, sim.z - sim.vz / sp * sim.rv * 0.6f, sim.rv, if (sim.town.mood.snow) 0xFFFFFF else if (sim.town.mood.night > 0.5f) 0xC9A8E0 else 0xF3E2C4) }
        fx.twinkle(sim.o, sim.town, dt)
        // le chemin de lumière vers ce qu'on peut attraper
        hintT -= dt; val i = sim.hint
        if (i >= 0 && hintT <= 0f && !(scene?.show ?: true)) {
            hintT = 0.09f; val dx = sim.o.x[i] - sim.x; val dz = sim.o.z[i] - sim.z; val d = sqrt(dx * dx + dz * dz); val k = (clock * 0.9f) % 1f; val a = sim.rv * 1.1f + (d - sim.rv * 1.1f) * k
            if (d > 0.1f) fx.add(BallFx.GLOW, sim.x + dx / d * a, sim.rv * (0.35f + 0.9f * sin(k * PI_F)), sim.z + dz / d * a, 0f, 0f, 0f, 0.8f, sim.rv * 0.22f, sim.rv * 0.05f, 0xFFD65A, 0.9f, 0f, 0f)
        }
    }

    /** Le doigt appelle la boule : elle roule vers lui, d'autant plus vite qu'il est loin. */
    private fun steer(sim: BallSim) {
        val x = fx0; val y = fy0
        if (x < 0f) { sim.inX = 0f; sim.inY = 0f; return }
        val k = 1f / (0.20f * min(w, h)); var dx = (x - ballSX) * k; var dy = (ballSY - y) * k; val l = sqrt(dx * dx + dy * dy)
        if (l < 0.22f) { sim.inX = 0f; sim.inY = 0f; return }
        val m = min(1f, 0.25f + l * 0.75f) / l; dx *= m; dy *= m; sim.inX = dx; sim.inY = dy
    }

    private fun pilot(sim: BallSim, dt: Float) {
        goalT -= dt
        if (goal < 0 || sim.o.state[goal] != BallObjects.WORLD || goalT <= 0f) { goal = sim.nearestWanted(); goalT = 2.5f }
        if (goal < 0) { sim.inX = 0.3f; sim.inY = 0.8f; return }
        val dx = sim.o.x[goal] - sim.x; val dz = sim.o.z[goal] - sim.z; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f)
        sim.inX = (cos(sim.yaw) * dx + sin(sim.yaw) * dz) / d * 0.75f; sim.inY = (sin(sim.yaw) * dx - cos(sim.yaw) * dz) / d * 0.75f
    }

    private fun reach(k: Float): Float { val tv = tan(fov * PI_F / 360f); return k / min(tv, tv * w / h) }

    private fun camera(sim: BallSim, dt: Float) {
        val tall = h > w
        fov = if (tall) 60f else 42f
        camR += (sim.rv - camR) * (1f - exp(-dt * 1.7f)); camYaw += (sim.yaw - camYaw) * (1f - exp(-dt * 7f))
        val pitch: Float; val dist: Float; val yaw: Float
        if (mode == Mode.SHOW) { showYaw += dt * 0.10f; yaw = showYaw; pitch = 0.40f; dist = camR * reach(if (tall) 3.1f else 4.0f) } else { yaw = camYaw; pitch = if (tall) 0.50f else 0.34f; dist = camR * reach(if (tall) 2.75f else 2.95f) * (1f - 0.12f * bell(0f, 0.5f) + 0.20f * bell(0.3f, 1.9f)) }
        val fx = sin(yaw); val fz = -cos(yaw)
        // en hauteur, on voit loin devant ; la boule reste dans le bas de l'image
        val ahead = camR * (if (mode == Mode.SHOW) 0f else if (tall) 2.0f else 0.9f); val up = camR * (if (mode == Mode.SHOW) (if (tall) -1.5f else -0.75f) else 0.9f)
        // téléphone couché, au menu : le titre est à gauche, la boule roule à droite
        val left = if (mode == Mode.SHOW && !tall) camR * 1.6f * w / h else 0f
        look[0] = sim.x + fx * ahead - cos(yaw) * left; look[1] = max(0f, sim.y - sim.rv) + camR * 0.4f + up; look[2] = sim.z + fz * ahead - sin(yaw) * left
        eye[0] = look[0] - fx * cos(pitch) * dist; eye[1] = look[1] + sin(pitch) * dist; eye[2] = look[2] - fz * cos(pitch) * dist
        focusK = 1f
        if (mode == Mode.INTRO) {
            // la plongée : du monument vu de haut jusqu'à la petite boule, sans coupure
            val k0 = (t / INTRO_T).coerceIn(0f, 1f); val k = k0 * k0 * (3f - 2f * k0); val kk = 1f - (1f - k) * (1f - k)
            val fi = sim.finalIndex; val tx = if (fi >= 0) sim.o.x[fi] else 0f; val tz = if (fi >= 0) sim.o.z[fi] else 0f
            val far = 62f; val d = exp(ln(far) + (ln(dist) - ln(far)) * k); val a = yaw - 0.9f * (1f - k); val pp = pitch + (0.42f - pitch) * (1f - k)
            for (i in 0..2) p0[i] = look[i]
            look[0] = tx + (p0[0] - tx) * kk; look[1] = 8f + (p0[1] - 8f) * kk; look[2] = tz + (p0[2] - tz) * kk
            eye[0] = look[0] - sin(a) * cos(pp) * d; eye[1] = look[1] + sin(pp) * d; eye[2] = look[2] + cos(a) * cos(pp) * d
        }
    }

    // ------------------------------------------------------------------ les fins
    private fun begin(sim: BallSim) {
        mode = Mode.FINALE; t = 0f; landed = 0; shellT = 0f; for (i in 0..2) { p0[i] = at[i]; e0[i] = eye[i] }; props.clear()
        val f = sim.town.finale
        if (f == BallFinale.SNOWMAN) for (id in listOf("carrot", "coal", "coal", "coal", "coal", "coal", "scarf", "tophat", "coal", "coal", "coal", "coal", "coal")) props.add(Prop(BallKinds[id]))
        if (f == BallFinale.PLANET) { props.add(Prop(BallKinds["moonlet"])); for (i in 0..8) props.add(Prop(BallKinds["cloud"])) }
        for (i in 0 until sim.o.n) if (sim.o.state[i] == BallObjects.STUCK) sim.o.t[i] = 1f
        sim.vx = 0f; sim.vz = 0f; sim.inX = 0f; sim.inY = 0f
    }
    private fun s(a: Float, b: Float, x: Float = t): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    private fun spin(ax: Float, ay: Float, az: Float, a: Float) { val sn = sin(a / 2f); mul(ax * sn, ay * sn, az * sn, cos(a / 2f), q[0], q[1], q[2], q[3], q) }
    private fun ease(target: FloatArray, tx: Float, ty: Float, tz: Float, k: Float) { target[0] += (tx - target[0]) * k; target[1] += (ty - target[1]) * k; target[2] += (tz - target[2]) * k }
    private fun pop(x: Float): Float { val u = x.coerceIn(0f, 1f) - 1f; return 1f + 2.7f * u * u * u + 1.7f * u * u }

    private fun finale(sc: BallScene, dt: Float) {
        val r = sc.sim.r; rad = r; val tall = h > w; fov = if (tall) 60f else 42f; val yaw = camYaw; val fx1 = sin(yaw); val fz1 = -cos(yaw); val soft = 1f - exp(-dt * 3.2f); squash = 0f
        // la place du bilan : le sujet monte (téléphone debout) ou se range à gauche (couché) avant que la carte n'arrive
        fun halfH(d: Float) = d * tan(fov * PI_F / 360f)
        fun aside(d: Float, from: Float): Float = if (tall) 0f else 0.46f * halfH(d) * w / h * s(from, from + 1.1f)
        when (sc.town.finale) {
            BallFinale.PLANET -> {
                squash = -0.12f * s(0f, 0.7f) * (1f - s(0.75f, 0.95f)) + 0.10f * s(0.8f, 1.0f) * (1f - s(1.0f, 1.9f))
                val up = max(0f, t - 0.85f); val y = 46f * up * up / (1f + 0.12f * up); val top = 520f; at[0] = p0[0]; at[2] = p0[2]; at[1] = p0[1] + min(y, top - (top * 0.12f) * exp(-(up - 3f) * 0.8f))
                tidy = 0.42f * s(1.8f, 4f); space = s(1.6f, 3.6f); planet = s(2.2f, 4.6f); showTown = t < 3.7f
                spin(0.25f, 0.95f, 0.1f, dt * (0.9f * s(0.6f, 1.6f) * (1f - 0.62f * s(3f, 5f))))
                if (t < 3f && t > 0.8f) for (i in 0..3) fx.add(if (i % 2 == 0) BallFx.SPARK else BallFx.GLOW, at[0] + (fx.rnd.nextFloat() - 0.5f) * r, at[1] - r, at[2] + (fx.rnd.nextFloat() - 0.5f) * r, 0f, -r * 2f, 0f, 0.8f, r * 0.3f, r * 0.05f, BallFx.BRIGHT[fx.rnd.nextInt(6)], 1f, 0f, 0.5f)
                val d = r * reach(if (tall) 2.0f else 2.25f); val k = s(0.6f, 3.4f); val side = aside(d, 4.5f)
                ease(look, at[0] + cos(yaw) * side, at[1] + halfH(d) * (if (tall) -0.36f else 0.10f) * k, at[2] + sin(yaw) * side, if (t < 1.2f) soft else 1f - exp(-dt * (14f + 22f * (1f - s(2.6f, 4f)))))
                val pit = 0.30f - 0.18f * k; ease(eye, look[0] - fx1 * cos(pit) * d, look[1] + sin(pit) * d, look[2] - fz1 * cos(pit) * d, if (t < 1.2f) soft else 1f - exp(-dt * (9f + 22f * (1f - s(2.6f, 4f)))))
                props[0].let { m -> val a = clock * 0.45f; m.s = r * 0.27f * pop((t - 4f) / 0.8f).coerceAtLeast(0f) * (if (t > 4f) 1f else 0f); m.p[0] = at[0] + cos(a) * r * 1.95f; m.p[1] = at[1] + r * (0.45f + 0.35f * sin(a)); m.p[2] = at[2] + sin(a) * r * 1.95f }
                for (i in 1 until props.size) { val c = props[i]; val a = i * 2.4f + clock * 0.16f; val e = sin(i * 1.7f) * 0.75f; val dx = cos(a) * cos(e); val dy = sin(e); val dz = sin(a) * cos(e); c.s = r * 0.13f * (if (t > 3.2f + i * 0.12f) pop((t - 3.2f - i * 0.12f) / 0.6f) else 0f); c.p[0] = at[0] + dx * r * 1.42f; c.p[1] = at[1] + dy * r * 1.42f; c.p[2] = at[2] + dz * r * 1.42f; upTo(dx, dy, dz, c.q) }
                if (t > 4.4f && landed == 0) { landed = 1; white = 0.35f; fx.confetti(look[0], look[1] + r * 2f, look[2], r, 90) }
                if (t > 4.4f) { shellT -= dt; if (shellT <= 0f) { shellT = 0.35f; val a = fx.rnd.nextFloat() * TWO_PI; fx.add(BallFx.SPARK, at[0] + cos(a) * r * 1.9f, at[1] + (fx.rnd.nextFloat() - 0.5f) * r * 3f, at[2] + sin(a) * r * 1.9f, 0f, 0f, 0f, 0.9f, r * 0.05f, r * 0.24f, 0xFFF1B0, 1f, 0f, 0f) } }
            }
            BallFinale.SNOWMAN -> {
                at[0] = p0[0]; at[1] = r + (p0[1] - r) * (1f - s(0f, 0.6f)); at[2] = p0[2]; snow = s(0.1f, 1.7f); tidy = 0.55f * s(0.3f, 1.6f); spin(0f, 1f, 0f, dt * 2.6f * (1f - s(0.6f, 1.7f)))
                val r1 = r * 0.72f; val r2 = r * 0.52f; val y1 = r * 1.78f; val y2 = y1 + r1 * 0.80f + r2 * 0.80f
                fun fall(t0: Float, y: Float): Float { val u = ((t - t0) / 0.55f).coerceIn(0f, 1f); return y + (1f - u * u) * r * 7f }
                fun jelly(t0: Float): Float { val u = t - t0 - 0.55f; return if (u < 0f) 0f else -0.17f * exp(-u * 5f) * cos(u * 17f) }
                extras = if (t > 2.3f) 2 else if (t > 1.5f) 1 else 0
                extra[0] = at[0]; extra[1] = fall(1.5f, y1) + r * jelly(1.5f) * 0.6f; extra[2] = at[2]; extra[3] = r1; extra[4] = jelly(1.5f) + 0.6f * jelly(2.3f)
                extra[5] = at[0]; extra[6] = fall(2.3f, y2) + r * (jelly(1.5f) * 0.3f + jelly(2.3f)); extra[7] = at[2]; extra[8] = r2; extra[9] = jelly(2.3f); squash = 0.7f * jelly(1.5f) + 0.4f * jelly(2.3f)
                if (landed == 0 && t > 2.05f) { landed = 1; fx.snowBurst(at[0], r * 1.7f, at[2], r) }; if (landed == 1 && t > 2.85f) { landed = 2; fx.snowBurst(at[0], y1 + r1 * 0.7f, at[2], r * 0.8f) }
                if (landed == 2 && t > 4.1f) { landed = 3; white = 0.25f; fx.grow(at[0], y2, at[2], r * 0.8f); fx.confetti(at[0], y2 + r * 1.6f, at[2], r, 80) }
                val bx = -fx1; val bz = -fz1; val rx = cos(yaw); val rz = sin(yaw); val qy = atan2(bx, bz); val hy = extra[6]
                fun set(p: Prop, a: Float, side: Float, y: Float, front: Float, sc0: Float) { p.p[0] = at[0] + rx * side + bx * front; p.p[1] = y; p.p[2] = at[2] + rz * side + bz * front; p.s = if (t > a) sc0 * pop((t - a) / 0.4f) else 0f; p.q[0] = 0f; p.q[1] = sin(qy / 2f); p.q[2] = 0f; p.q[3] = cos(qy / 2f) }
                set(props[0], 3.1f, 0f, hy - r2 * 0.05f, r2 * 0.92f, r2 * 0.95f); set(props[1], 3.3f, r2 * 0.36f, hy + r2 * 0.30f, r2 * 0.84f, r2 * 0.115f); set(props[2], 3.35f, -r2 * 0.36f, hy + r2 * 0.30f, r2 * 0.84f, r2 * 0.115f)
                for (i in 0..2) { val e = 0.45f - i * 0.38f; set(props[3 + i], 3.45f + i * 0.1f, 0f, extra[1] + r1 * sin(e), r1 * cos(e) * 0.99f, r1 * 0.10f) }
                set(props[6], 3.2f, 0f, extra[1] + r1 * 0.86f, 0f, r2 * 0.80f); set(props[7], 3.7f, 0f, hy + r2 * 0.80f + max(0f, 4.05f - t) * r * 3f, 0f, r2 * 0.70f)
                for (i in 0..4) { val a = (i - 2) * 0.33f; set(props[8 + i], 3.5f + 0.06f * i, r2 * 0.42f * sin(a) * 1.25f, hy - r2 * (0.42f - 0.20f * (1f - cos(a)) * 3f), r2 * (0.86f - 0.05f * kotlin.math.abs(i - 2)), r2 * 0.062f) }
                if (t > 3.7f) props[7].s = r2 * 0.70f
                shellT -= dt; if (shellT <= 0f) { shellT = 0.12f; fx.snow(look[0], look[1], look[2], r * 1.5f, 5) }
                val d = r * reach(if (tall) 2.85f else 3.0f); val pit = 0.16f; val side = aside(d, 3.8f); ease(look, at[0] + cos(yaw) * side, r * 2f - halfH(d) * (if (tall) 0.27f else -0.13f), at[2] + sin(yaw) * side, soft); ease(eye, look[0] - fx1 * cos(pit) * d, look[1] + sin(pit) * d + r * 0.6f, look[2] - fz1 * cos(pit) * d, soft)
            }
            BallFinale.FIREWORKS -> {
                squash = -0.16f * s(0f, 0.75f) * (1f - s(0.8f, 0.95f)) + 0.14f * s(0.85f, 1f)
                val up = max(0f, t - 0.85f); val top = 64f; at[0] = p0[0]; at[2] = p0[2]; at[1] = p0[1] + (top - p0[1]) * (1f - (1f - min(1f, up / 1.35f)).let { it * it }); spin(0.7f, 0.2f, 0.7f, dt * 5f * s(0.8f, 1.3f))
                if (up > 0f && burst < 0f) for (i in 0..4) fx.add(if (i % 2 == 0) BallFx.GLOW else BallFx.SPARK, at[0] + (fx.rnd.nextFloat() - 0.5f) * r, at[1] - r * 0.8f, at[2] + (fx.rnd.nextFloat() - 0.5f) * r, (fx.rnd.nextFloat() - 0.5f) * r, -r * 3f, (fx.rnd.nextFloat() - 0.5f) * r, 0.9f, r * 0.35f, r * 0.06f, BallFx.BRIGHT[fx.rnd.nextInt(6)], 1f, r, 0.5f)
                val rx = cos(yaw); val rz = sin(yaw)
                if (burst >= 0f) burst += dt
                if (up > 1.4f && burst < 0f) { burst = 0f; showBall = false; white = 0.85f; for (i in 0..2) fx.shell(at[0], at[1], at[2], r * (1.5f + 0.8f * i), 0, BallFx.SHELL[i], rx, rz); shellT = 0.7f }
                if (burst > 0f) { shellT -= dt; if (shellT <= 0f) { shellT = 0.36f; landed++; val a = (fx.rnd.nextFloat() - 0.5f); val b = (fx.rnd.nextFloat() - 0.5f); fx.shell(at[0] + rx * a * r * (if (tall) 4.6f else 9f), top + b * r * 4.4f, at[2] + rz * a * r * (if (tall) 4.6f else 9f), r * (1.05f + 0.75f * fx.rnd.nextFloat()), landed % 3, BallFx.SHELL[landed % 6], rx, rz) } }
                val d = r * reach(3.4f); val side = aside(d, 3.6f); ease(look, at[0] + rx * side, min(at[1], top) - r * (if (tall) 2.9f else 1.2f) * s(1f, 2.4f), at[2] + rz * side, 1f - exp(-dt * 5f)); ease(eye, look[0] - fx1 * d, max(r * 1.2f, look[1] - r * 3.0f * s(1f, 2.4f)), look[2] - fz1 * d, 1f - exp(-dt * 4f))
            }
        }
        white = max(0f, white - dt * 1.6f)
    }

    companion object { const val INTRO_T = 3.0f }
}
