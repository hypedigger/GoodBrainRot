package com.goodbrainrot.app.ui.mine

import android.util.Log
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Un éclat de roche ou de cristal, trop petit pour compter : il vole, rebondit, disparaît. */
internal class Chip { var life = 0f; var full = 1f; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var s = 0f; var a = 0f; var w = 0f; var tint = 0; var kind = 0 }

// ===========================================================================
// « Mine de rien » — la mise en scène : le doigt et la caméra, les éclats et la poussière, les fondus d'une galerie à l'autre, la salle
// des trouvailles où les os viennent se poser. Le jeu lui-même est dans MineSim.
// ===========================================================================
internal class MineStage {
    enum class Mode { HALL, PLAY }
    @Volatile var pending: MineScene? = null; @Volatile var scene: MineScene? = null; private set
    @Volatile var mode = Mode.HALL; private set
    /** Temps depuis l'arrivée dans ce lieu (s). */
    @Volatile var t = 0f; private set
    @Volatile var paused = false; @Volatile var broken = false; private set
    /** Part des éclats et de la poussière à montrer (moins sur un appareil lent). */
    var rich = 1f
    val fx = BallFx(); var clock = 0f; private set; val miner = MineMiner(); val chips = Array(260) { Chip() }; private var chipAt = 0
    /** Ce que le jeu annonce, relayé à l'écran (sons, points). */
    val news = ConcurrentLinkedQueue<MineEvent>()

    // ---- la salle : os et fossiles déjà trouvés (un nombre par animal, un bit par morceau), et ceux qui viennent se poser
    @Volatile var bones = IntArray(MineBones.DINOS); @Volatile var fossils = 0; @Volatile var dino = 0
    @Volatile var arriving = IntArray(0); @Volatile var arrivingFossils = IntArray(0)
    /** Le menu est à l'écran : la caméra tourne doucement et laisse sa place au bandeau. */
    @Volatile var menu = true
    private var landed = 0
    /** Tout s'est posé, et l'enfant a eu le temps de regarder. */
    val settled: Boolean get() = mode == Mode.HALL && t > ARRIVE + 0.55f * (arriving.size + arrivingFossils.size) + (if (whole) 4.2f else 1.9f)
    /** Le squelette vient d'être fini. */
    val whole: Boolean get() = arriving.isNotEmpty() && bones[dino] == MineBones.ALL
    fun hurry() { if (mode == Mode.HALL && t > 0.9f) fast = true }
    @Volatile private var fast = false

    // ---- doigt (pixels de la vue ; < 0 : levé)
    @Volatile private var px = -1f; @Volatile private var py = -1f; @Volatile private var fresh = false
    fun touch(x: Float, y: Float) { px = x; py = y; fresh = true; hurry() }
    fun release() { px = -1f }
    /** Où est le mineur à l'écran, en pixels (la main qui montre). */
    @Volatile var manX = 0f; @Volatile var manY = 0f; @Volatile var goalX = 0f; @Volatile var goalY = 0f

    /** La porte à l'écran, une fois ouverte : le repère du bord la montre quand elle est hors de l'image. */
    @Volatile var doorX = 0f; @Volatile var doorY = 0f; @Volatile var doorOpen = false

    // ---- ce que le rendu dessine
    val eye = FloatArray(3); val look = FloatArray(3); var fov = 34f; var w = 1f; var h = 1f; var focus = 1f; var span = 9f
    /** Voile noir des fondus, 0 à 1. */
    @Volatile var fade = 1f; private set
    var shake = 0f; val pulse = FloatArray(4); var pulseColor = 0xFFC070; private var cx = 0f; private var cz = 0f; private var dustT = 0f; private var hintT = 0f; private var beatT = 0f

    @Volatile private var ticket = 0
    val current: Boolean get() = scene?.ticket == ticket
    /** Un lieu préparé d'avance, pour que rien ne se fasse attendre : prêt ([spare]) ou encore en chantier ([spareTag] seul). */
    private var spare: MineScene? = null; private var spareTag = ""; private var wanted = -1; private val gate = Any()
    /** Prépare un lieu sur un fil à part ; [make] peut prendre son temps. Il apparaît dès qu'il est prêt. */
    fun open(make: (Int) -> MineScene) { val token = ++ticket; build(make, token) { if (token == ticket) pending = it } }
    /** Prépare d'avance le lieu [tag], sans le montrer. */
    fun prepare(tag: String, make: (Int) -> MineScene) { synchronized(gate) { spare = null; spareTag = tag; wanted = -1 }; build(make, -1) { s -> synchronized(gate) { if (spareTag == tag) { if (wanted >= 0) { s.ticket = wanted; if (wanted == ticket) pending = s; spareTag = "" } else spare = s } } } }
    /** Va au lieu [tag] : tout de suite s'il est prêt, sinon dès qu'il l'est. */
    fun enter(tag: String, make: (Int) -> MineScene) {
        synchronized(gate) { if (spareTag == tag) { val token = ++ticket; val s = spare; if (s != null) { s.ticket = token; spare = null; spareTag = ""; pending = s } else wanted = token; return } }
        open(make)
    }
    private fun build(make: (Int) -> MineScene, token: Int, ready: (MineScene) -> Unit) {
        Thread({ try { val t0 = System.nanoTime(); val s = make(token); Log.i("Mine", "place ready in ${(System.nanoTime() - t0) / 1_000_000} ms, ${s.props.size} props, ${s.landCount / 3} land triangles"); ready(s) } catch (e: Throwable) { Log.e("Mine", "place", e); broken = true } }, "mine-place").apply { priority = Thread.NORM_PRIORITY - 1; start() }
    }

    private fun adopt(s: MineScene) {
        if (scene == null) fade = 0f // (l'écran se dévoile lui-même la première fois)
        scene = s; pending = null; mode = if (s.hall) Mode.HALL else Mode.PLAY; t = 0f; fx.clear(); for (c in chips) c.life = 0f; px = -1f; shake = 0f; pulse[3] = 0f; jab = 0f; doorOpen = false; landed = 0; fast = false; news.clear(); s.sim?.let { cx = it.x; cz = it.z }; camera(s, 0f, true)
    }
    fun step(dt0: Float) {
        val dt = if (paused) 0f else dt0; clock += dt; val p = pending
        if (p != null) { fade = if (scene == null) 1f else min(1f, fade + dt0 / 0.32f); if (fade >= 1f) adopt(p) } else fade = max(0f, fade - dt0 / 0.45f)
        val s = scene ?: return; t += dt * (if (fast && mode == Mode.HALL) 3f else 1f); shake *= exp(-dt * 7f); pulse[3] *= exp(-dt * 6f); if (pulse[3] < 0.01f) pulse[3] = 0f
        val sim = s.sim; if (sim != null) play(s, sim, dt) else hall(s, dt)
        for (c in chips) if (c.life > 0f) { c.life -= dt; c.vy -= 11f * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.z += c.vz * dt; c.a += c.w * dt; if (c.y < c.s * 0.2f) { c.y = c.s * 0.2f; if (c.vy < -0.8f) { c.vy *= -0.32f; c.vx *= 0.5f; c.vz *= 0.5f; c.w *= 0.5f } else { c.vy = 0f; c.vx = 0f; c.vz = 0f; c.w = 0f } } }
        fx.step(dt); camera(s, dt, false)
    }

    // ------------------------------------------------------------------ une galerie
    /** Un coup d'outil contre ce qui ne se casse pas (secondes qui restent). */
    private var jab = 0f
    private fun play(s: MineScene, sim: MineSim, dt: Float) {
        val fx0 = px; if (fx0 >= 0f && t > 0.25f) { val g = ground(fx0, py, 0.35f); if (g) sim.goTo(hitX, hitZ); fresh = false }
        var left = dt; while (left > 1e-4f) { val d = min(left, 1f / 50f); sim.step(d); left -= d }
        while (true) { val e = sim.poll() ?: break; show(s, sim, e); if (news.size < 400) news.add(e) }
        jab = max(0f, jab - dt); miner.pose(sim.x, sim.z, sim.yaw, sim.walk, sim.speed, if (jab > 0f) 1f else sim.working, sim.clear && sim.clearT in 0.15f..1.3f, sim.tool, clock, dt)
        // la poussière et les éclats qui jaillissent sous l'outil
        dustT -= dt; if (sim.working > 0f && dustT <= 0f) { dustT = 0.045f; val m = miner.point; val bx = -sin(sim.yaw); val bz = -cos(sim.yaw); shake = max(shake, 0.05f + 0.02f * sim.tool)
            chip(m[0], m[1], m[2], bx * 1.6f, 1.9f, bz * 1.6f, 1.5f, 0.035f + 0.045f * r(), s.look.rock, 0.6f); if (r() < 0.6f) puff(BallFx.PUFF, m[0], m[1], m[2], bx * 0.5f + u() * 0.5f, 0.35f, bz * 0.5f + u() * 0.5f, 0.75f, 0.10f, 0.50f, dust(s), 0.20f, 0f, 1.6f); if (r() < 0.45f) fx.add(BallFx.SPARK, m[0], m[1], m[2], bx * 2f + u() * 2f, 1.6f * r() + 0.4f, bz * 2f + u() * 2f, 0.22f, 0.10f, 0.02f, 0xFFD890, 0.9f, 5f, 0.5f) }
        // ce qui reste à trouver brille quand l'enfant hésite
        hintT -= dt; val b = sim.hint; if (b != null && hintT <= 0f && sim.working <= 0f) { hintT = 0.10f; val a = r() * TWO_PI; fx.add(BallFx.GLOW, b.x + cos(a) * 0.62f, 0.15f + 1.0f * r(), b.z + sin(a) * 0.62f, 0f, 0.55f, 0f, 0.8f, 0.11f, 0.02f, 0xFFD87A, 0.95f, 0f, 0f) }
        // la porte est ouverte : des poussières dorées glissent au ras du sol et entrent dans le tunnel, sans fin
        if (sim.opened && hintT <= 0f) { hintT = 0.09f; val a = u(); val d = 0.6f + 2.4f * r(); fx.add(BallFx.GLOW, sim.exitX + a * (0.45f + 0.30f * d), 0.12f + 0.9f * r() * r(), sim.exitZ + 0.5f + d, -a * (0.45f + 0.30f * d) * 0.45f, 0.10f, -0.9f - 0.45f * d, 1.5f, 0.10f, 0.03f, 0xFFD890, 0.85f, 0f, 0f) }
        // plus la suite est longue, plus l'air est chargé d'étincelles
        beatT -= dt; if (sim.times >= 3 && beatT <= 0f) { beatT = 0.16f - 0.025f * sim.times; val a = r() * TWO_PI; fx.add(BallFx.GLOW, sim.x + cos(a) * 0.6f, 0.1f, sim.z + sin(a) * 0.6f, 0f, 1.5f + r(), 0f, 0.7f, 0.10f, 0.02f, if (sim.times >= 5) 0xFFB040 else 0xFFDE90, 0.8f, 0f, 0f) }
        for (f in sim.finds) if (f.hide != Hide.CHEST && f.t in 0.3f..2.4f && r() < dt * 26f) { val a = r() * TWO_PI; fx.add(BallFx.GLOW, f.x + cos(a) * 0.7f, 1.0f + r(), f.z + sin(a) * 0.7f, 0f, 0.3f, 0f, 0.7f, 0.12f, 0.02f, 0xFFE6A8, 0.9f, 0f, 0f) }
    }
    private fun r() = fx.rnd.nextFloat(); private fun u() = fx.rnd.nextFloat() * 2f - 1f
    /** De la poussière : moins de nuages, un peu plus gros, sur un appareil lent. */
    private fun puff(k: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, s0: Float, s1: Float, c: Int, a: Float, g: Float, d: Float) { if (rich >= 1f || r() < rich) fx.add(k, x, y, z, vx, vy, vz, life, s0, s1 * (1.25f - 0.25f * rich), c, a, g, d) }
    private fun dust(s: MineScene) = mix(s.look.rock, 0xFFFFFF, 0.04f)
    private fun mix(a: Int, b: Int, k: Float): Int { var o = 0; for (i in 0..2) { val p = (a shr (8 * i)) and 255; val q = (b shr (8 * i)) and 255; o = o or ((p + (q - p) * k).toInt() shl (8 * i)) }; return o }
    private fun chip(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, wide: Float, size: Float, tint: Int, life: Float, kind: Int = 0) {
        if (rich < 1f && r() > rich) return; val c = chips[chipAt]; chipAt = (chipAt + 1) % chips.size; c.full = life * (0.8f + 0.5f * r()); c.life = c.full; c.x = x; c.y = y; c.z = z; c.vx = vx + u() * wide; c.vy = vy * (0.6f + 0.8f * r()); c.vz = vz + u() * wide; c.s = size; c.a = r() * TWO_PI; c.w = u() * 16f; c.tint = tint; c.kind = kind
    }
    private fun flash(x: Float, y: Float, z: Float, k: Float, c: Int) { if (k < pulse[3]) return; pulse[0] = x; pulse[1] = y; pulse[2] = z; pulse[3] = k; pulseColor = c }

    private fun show(s: MineScene, sim: MineSim, e: MineEvent) {
        val x = e.x; val z = e.z; val m = sim.times
        when (e.type) {
            MineEvent.HIT -> { for (i in 0..5) chip(x + u() * 0.3f, 0.5f + 0.6f * r(), z + u() * 0.3f, 0f, 2.4f, 0f, 2.2f, 0.05f + 0.06f * r(), s.look.rock, 0.7f); for (i in 0..2) puff(BallFx.PUFF, x + u() * 0.4f, 0.6f, z + u() * 0.4f, u(), 0.5f, u(), 0.7f, 0.18f, 0.65f, dust(s), 0.24f, 0f, 1.5f); shake = max(shake, 0.12f) }
            MineEvent.BREAK -> {
                val hard = e.a == Rock.HARD.ordinal; val shiny = e.a == Rock.VEIN.ordinal; val gold = e.a == Rock.ORE.ordinal; val n = 13 + 4 * m
                for (i in 0 until n) { val a = r() * TWO_PI; val v = 1.4f + 2.2f * r(); chip(x + cos(a) * 0.35f, 0.2f + 0.9f * r(), z + sin(a) * 0.35f, cos(a) * v, 3.4f, sin(a) * v, 0.6f, 0.07f + 0.10f * r() * r() + 0.04f * r(), if (hard) s.look.hard else s.look.rock, 0.95f) }
                for (i in 0..9) { val a = i * TWO_PI / 10f; puff(BallFx.PUFF, x + cos(a) * 0.3f, 0.35f + 0.5f * r(), z + sin(a) * 0.3f, cos(a) * 1.7f, 0.5f + 0.4f * r(), sin(a) * 1.7f, 0.9f + 0.4f * r(), 0.30f, 1.05f, dust(s), 0.30f, 0f, 2.2f) }
                if (shiny || gold) { val c = if (gold) 0xFFC040 else s.look.vein; for (i in 0..11) { val a = r() * TWO_PI; fx.add(BallFx.SPARK, x, 0.7f, z, cos(a) * 3f, 1.5f + 3f * r(), sin(a) * 3f, 0.55f, 0.26f, 0.04f, c, 1f, 6f, 0.8f) }; flash(x, 0.7f, z, 2.6f, c); if (shiny) for (i in 0..6) chip(x, 0.7f, z, u() * 2f, 3.5f, u() * 2f, 1f, 0.07f + 0.05f * r(), s.look.vein, 1.0f, 1) } else flash(x, 0.7f, z, 0.6f + 0.35f * m, 0xFFC880)
                if (m >= 3) for (i in 0 until 3 * m) { val a = r() * TWO_PI; fx.add(BallFx.SPARK, x, 0.6f, z, cos(a) * (2f + m * 0.6f), 2f + 2.5f * r(), sin(a) * (2f + m * 0.6f), 0.5f, 0.20f, 0.03f, if (i % 2 == 0) 0xFFB648 else 0xFFE9B0, 1f, 7f, 0.6f) }
                shake = max(shake, 0.30f + 0.09f * m); s.sim?.blocks?.minByOrNull { b -> if (b.alive) 1e9f else (b.x - x) * (b.x - x) + (b.z - z) * (b.z - z) }?.let { s.broke(it) }
            }
            MineEvent.STREAK -> { for (i in 0 until 8 + 5 * m) { val a = i * TWO_PI / (8 + 5 * m); puff(BallFx.PUFF, x + cos(a) * 0.5f, 0.12f, z + sin(a) * 0.5f, cos(a) * (3f + m), 0.4f, sin(a) * (3f + m), 0.7f, 0.22f, 0.8f, dust(s), 0.30f, 0f, 2.8f) }; flash(x, 0.9f, z, 2.2f + 0.6f * m, 0xFFB850); shake = max(shake, 0.5f + 0.12f * m) }
            MineEvent.LOAD -> if (e.a != Piece.STONE) fx.add(BallFx.SPARK, x, 0.95f, z, 0f, 0.8f, 0f, 0.35f, 0.24f, 0.03f, if (e.a == Piece.GOLD) 0xFFCC50 else if (e.a == Piece.JEWEL) 0xFF8A70 else s.look.vein, 1f, 0f, 0f) else puff(BallFx.PUFF, x, 0.9f, z, 0f, 0.4f, 0f, 0.4f, 0.08f, 0.28f, dust(s), 0.25f, 0f, 1f)
            MineEvent.DROP -> { for (i in 0..5) { val a = i * TWO_PI / 6f; puff(BallFx.PUFF, x + cos(a) * 0.5f, 0.1f, z + sin(a) * 0.5f, cos(a) * 1.5f, 0.2f, sin(a) * 1.5f, 0.6f, 0.16f, 0.55f, dust(s), 0.32f, 0f, 2f) }; shake = max(shake, 0.30f) }
            MineEvent.TIP -> { val k = if (sim.side > 0) 1 else 0; for (i in 0..11) puff(BallFx.PUFF, sim.plan.hopX[k] + u() * 0.5f, 0.5f, sim.plan.hopZ[k] + u() * 0.5f, u(), 0.9f, u(), 1.1f, 0.20f, 0.9f, dust(s), 0.26f, 0f, 1.5f); shake = max(shake, 0.18f) }
            MineEvent.FOUND -> { for (i in 0..15) { val a = i * TWO_PI / 16f; fx.add(BallFx.SPARK, x, 0.9f, z, cos(a) * 3.2f, 1.6f, sin(a) * 3.2f, 0.6f, 0.24f, 0.04f, 0xFFE4A0, 1f, 3f, 1.2f) }; flash(x, 1.2f, z, 3.4f, 0xFFDC90) }
            MineEvent.CHEST -> { for (i in 0..25) { val a = r() * TWO_PI; fx.add(BallFx.SPARK, x, 0.6f, z, cos(a) * 1.6f, 2.5f + 3f * r(), sin(a) * 1.6f, 0.8f, 0.24f, 0.04f, if (i % 3 == 0) 0xFF8468 else 0xFFD468, 1f, 5f, 0.6f) }; flash(x, 1f, z, 3.6f, 0xFFC050) }
            MineEvent.CLEAR -> { shake = 0.6f }
            MineEvent.KNOCK -> { jab = 0.13f; val dx = x - sim.x; val dz = z - sim.z; fx.add(BallFx.RING, x - dx * 0.2f, 0.62f, z - dz * 0.2f, 0f, 0f, 0f, 0.30f, 0.10f, 0.40f, if (e.a == 1) 0xC8A078 else 0x90A8C8, 0.42f, 0f, 0f) }
            MineEvent.OPEN -> {
                for (i in 0..13) chip(x + u() * 0.7f, 2.3f, z + 0.65f, u() * 0.5f, 0.6f, 0.7f * r(), 0.5f, 0.05f + 0.06f * r(), s.look.bed, 1.1f)
                for (i in 0..15) puff(BallFx.PUFF, x + u() * 0.8f, 0.15f + 0.5f * r(), z + 0.7f, u() * 1.3f, 0.35f * r(), 0.6f + 1.6f * r(), 1.3f, 0.35f, 1.3f, dust(s), 0.26f, 0f, 1.4f)
                for (i in 0..33) { val a = r() * TWO_PI; fx.add(BallFx.SPARK, x + u() * 0.5f, 0.5f + 1.5f * r(), z + 0.7f, cos(a) * 2.2f, 1.2f + 2.6f * r(), 1.2f + 2.6f * r(), 0.9f, 0.26f, 0.04f, if (i % 3 == 0) 0xFFF0C8 else 0xFFC060, 1f, 4.5f, 0.6f) }
                flash(x, 1.2f, z + 1.0f, 5f, 0xFFC880); shake = 0.8f
            }
        }
    }

    // ------------------------------------------------------------------ la salle des trouvailles
    /** Avancement (0 à 1) du morceau [k] qui arrive ; au-delà, il est posé. */
    fun arrival(k: Int) = ((t - ARRIVE - 0.55f * k) / 0.62f)
    private fun hall(s: MineScene, dt: Float) {
        val n = arriving.size + arrivingFossils.size
        while (landed < n && arrival(landed) >= 1f) {
            val k = landed++; val last = landed == arriving.size && whole; val p = FloatArray(3); rest(s, k, p); for (i in 0..13) { val a = r() * TWO_PI; fx.add(if (i % 2 == 0) BallFx.SPARK else BallFx.PUFF, p[0], p[1], p[2], cos(a) * 1.8f, 1.8f * r(), sin(a) * 1.8f, 0.7f, 0.22f, if (i % 2 == 0) 0.03f else 0.7f, if (i % 2 == 0) 0xFFDF98 else 0xE8D8B8, if (i % 2 == 0) 1f else 0.25f, if (i % 2 == 0) 4f else 0f, 1.5f) }; flash(p[0], p[1] + 0.4f, p[2] + 0.5f, 1.8f, 0xFFD890); shake = 0.25f; news.add(MineEvent(if (last) WHOLE else LANDED, k, p[0], p[2]))
            if (last) { shake = 0.7f; flash(s.boneX, 2f, s.boneZ + 1f, 4f, 0xFFD890); for (i in 0..59) { val a = r() * TWO_PI; val v = 2f + 3f * r(); fx.add(if (i % 2 == 0) BallFx.CONFETTI else BallFx.SPARK, s.boneX, 1.8f, s.boneZ, cos(a) * v, 3f + 3f * r(), sin(a) * v, if (i % 2 == 0) 3f else 1f, if (i % 2 == 0) 0.075f else 0.26f, if (i % 2 == 0) 0.075f else 0.03f, BallFx.PARTY[i % 6], 1f, if (i % 2 == 0) 2.6f else 5f, 0.9f) } }
        }
        if (whole && landed >= arriving.size && r() < dt * 14f) { val a = r() * TWO_PI; fx.add(BallFx.GLOW, s.boneX + cos(a) * 2.2f, 0.2f + r(), s.boneZ + sin(a) * 1.5f, 0f, 0.9f, 0f, 1.4f, 0.13f, 0.02f, 0xFFE0A0, 0.9f, 0f, 0f) }
        // la poussière danse dans la lumière
        if (r() < dt * 5f) fx.add(BallFx.GLOW, u() * 3.6f, 0.4f + 2.6f * r(), u() * 2.6f, u() * 0.12f, 0.05f, u() * 0.12f, 3.5f, 0.035f, 0.03f, 0xFFDFB0, 0.45f, 0f, 0f)
    }
    /** Où se pose l'arrivée [k] : milieu du morceau. */
    fun rest(s: MineScene, k: Int, o: FloatArray) {
        if (k < arriving.size) { val g = MineBones.kind(dino, arriving[k] % MineBones.PARTS).near; val x = 0f; val y = (g.lo[1] + g.hi[1]) / 2f; val z = (g.lo[2] + g.hi[2]) / 2f; o[0] = s.boneX + (x * cos(s.boneYaw) + z * sin(s.boneYaw)) * s.boneS; o[1] = y * s.boneS; o[2] = s.boneZ + (-x * sin(s.boneYaw) + z * cos(s.boneYaw)) * s.boneS }
        else { val p = s.shelf[arrivingFossils[k - arriving.size]]; o[0] = p[0]; o[1] = p[1] + 0.25f; o[2] = p[2] }
    }

    // ------------------------------------------------------------------ caméra
    private var hitX = 0f; private var hitZ = 0f
    /** Le point du plan de hauteur [y] sous le pixel (x, y). */
    private fun ground(sx: Float, sy: Float, y: Float): Boolean {
        var fx = look[0] - eye[0]; var fy = look[1] - eye[1]; var fz = look[2] - eye[2]; val l = 1f / sqrt(fx * fx + fy * fy + fz * fz); fx *= l; fy *= l; fz *= l; val rl = 1f / sqrt(fx * fx + fz * fz); val rx = -fz * rl; val rz = fx * rl; val ux = -rz * fy; val uy = rz * fx - rx * fz; val uz = rx * fy
        val th = tan(fov * PI_F / 360f); val a = (2f * sx / w - 1f) * th * w / h; val b = (1f - 2f * sy / h) * th; val dx = fx + rx * a + ux * b; val dy = fy + uy * b; val dz = fz + rz * a + uz * b; if (dy > -0.05f) return false; val k = (y - eye[1]) / dy; hitX = eye[0] + dx * k; hitZ = eye[2] + dz * k; return true
    }
    private fun ease(a: Float): Float { val k = a.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    private fun camera(s: MineScene, dt: Float, cut: Boolean) {
        val tall = h > w; val asp = w / h; val sim = s.sim
        if (sim != null) {
            fov = 34f; val th = tan(fov * PI_F / 360f); val pitch = if (tall) 0.80f else 0.74f; val dist0 = max((if (tall) 5.7f else 7.8f) / (2f * th * asp), 5.9f / (2f * th)); val dist = dist0 * (1f + 0.10f * (1f - ease(t / 1.2f)))
            // elle suit le mineur, un peu en avance, et ne montre pas trop de roche nue
            val hw = dist * th * asp; val minX = s.cx(1) - 0.9f + hw * 0.80f; val maxX = s.cx(s.w - 2) + 0.9f - hw * 0.80f; val hh = dist * th / sin(pitch); val minZ = s.cz(1) - 1.6f + hh * 0.72f; val maxZ = s.cz(s.h - 2) + 0.7f - hh * 0.70f
            var gx = sim.x + sin(sim.yaw) * 0.5f * min(1f, sim.speed); var gz = sim.z + cos(sim.yaw) * 0.5f * min(1f, sim.speed) - 0.2f; if (sim.clear && sim.clearT > 0.35f && sim.idle > 0.3f && sim.clearT < 2.6f) { gx += ((sim.exitX - gx) / 2f).coerceIn(-1.9f, 1.9f); gz += ((sim.exitZ - gz) / 2f).coerceIn(if (tall) -3.0f else -1.6f, 1.6f) }
            gx = if (minX < maxX) gx.coerceIn(minX, maxX) else (minX + maxX) / 2f; gz = if (minZ < maxZ) gz.coerceIn(minZ, maxZ) else (minZ + maxZ) / 2f
            if (cut) { cx = gx; cz = gz } else { val k = 1f - exp(-dt * 3.2f); cx += (gx - cx) * k; cz += (gz - cz) * k }
            look[0] = cx; look[1] = 0.45f; look[2] = cz; eye[0] = cx; eye[1] = 0.45f + sin(pitch) * dist; eye[2] = cz + cos(pitch) * dist; focus = dist; span = max(hw, hh) * 1.08f
        } else {
            fov = if (tall) 40f else 32f; val th = tan(fov * PI_F / 360f); val yaw = 0.14f * sin(clock * 0.16f); val pitch = 0.36f; val wide = if (menu) (if (tall) 5.6f else 8.4f) else (if (tall) 5.5f else 6.6f); val dist = max(wide / (2f * th * asp), (if (menu) 5.8f else 4.6f) / (2f * th)) * (1f + 0.06f * (1f - ease(t / 1.6f)))
            val hw = dist * th * asp; val sx = if (tall) s.boneX + 0.25f else if (menu) s.boneX + hw * 0.30f else s.boneX + 0.7f; val sy = if (tall) 1.35f - (if (menu) -0.01f else 0.11f) * dist * th * 2f else if (menu) 1.12f else 1.35f
            look[0] = sx; look[1] = sy; look[2] = s.boneZ; eye[0] = sx + sin(yaw) * cos(pitch) * dist; eye[1] = sy + sin(pitch) * dist; eye[2] = s.boneZ + cos(yaw) * cos(pitch) * dist; focus = dist; span = 6.2f
        }
        if (shake > 0.01f) { val a = shake * 0.075f; look[0] += a * sin(clock * 67f); look[1] += a * 0.6f * sin(clock * 53f + 2f); look[2] += a * sin(clock * 59f + 1f) }
    }
    companion object { const val ARRIVE = 0.7f; const val LANDED = 100; const val WHOLE = 101 }
}
