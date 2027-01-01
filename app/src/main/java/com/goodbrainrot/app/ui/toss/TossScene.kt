package com.goodbrainrot.app.ui.toss

import android.opengl.Matrix
import com.goodbrainrot.app.ui.toybox.ToyGfx
import com.goodbrainrot.app.ui.toybox.ToyMesh
import com.goodbrainrot.app.ui.toybox.ToyScene
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Le grand lancer — la mise en scène 3D : yéti en fourrure, boule qui vole, piste enneigée. Même contrat que [ToyScene]. */
internal class TossScene(first: TossWorld) : ToyScene {
    private val place = first.place; private val snowy = place == TossPlace.SNOW; private val dust = place.dust
    private val desk = TossDesk()
    private val taps = java.util.concurrent.atomic.AtomicInteger()
    /** Record à battre, en nombre affiché ; une étoile l'attend sur la piste. */
    @Volatile var record = 0
    /** Un événement et le numéro de sa partie : l'écran n'écoute que [run]. */
    class Heard(val run: Int, val event: TossEvent)
    val heard = ConcurrentLinkedQueue<Heard>()
    val run: Int get() = desk.asked
    @Volatile var phase = TossPhase.READY; private set
    @Volatile var distance = 0; private set
    @Volatile var closing = 1f; private set
    @Volatile var puffs = 0; private set
    /** Ce que le son suit d'image en image. */
    val air = TossAir()

    fun load(w: TossWorld, now: Boolean) { taps.set(0); desk.load(w, now) }
    fun play() = desk.play()
    fun tap() { taps.incrementAndGet() }
    /** À l'écran de départ : un grand coup de gourdin dans le titre. */
    fun smash() { swing = 0f }
    @Volatile private var swing = -1f; private var broke = false

    private var w = first
    private lateinit var m: List<ToyMesh>
    private val rig = TossArt.rig(); private val mouthZ by lazy { TossArt.mouthZ() }
    private val root = FloatArray(16); private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16)
    private val spring = FloatArray(8); private val speed = FloatArray(8)
    private var time = 0f; private var fresh = true; private var play = 0f
    private var cx = 0f; private var cy = 1.4f; private var cd = 8f; private var blink = 2f; private var joy = 0f; private var twist = 0f; private var crumb = 0f; private var squash = 0f
    /** D'où part l'image quand elle revient au yéti, et de quel côté elle regarde. */
    private var bx = 0f; private var by = 0f; private var bd = 0f; private var from = TossPhase.READY; private var side = 0.10f

    override fun build() = TossArt.jobs(place)
    override fun ready(m: List<ToyMesh>) { this.m = m }
    private fun toward(i: Int, to: Float, k: Float, d: Float, dt: Float): Float { val n = if (dt > 0.02f) 3 else 1; val s = dt / n; repeat(n) { speed[i] += ((to - spring[i]) * k - speed[i] * d) * s; spring[i] += speed[i] * s }; return spring[i] }
    private fun ease(x: Float, to: Float, r: Float, dt: Float) = x + (to - x) * (1f - exp(-r * dt))
    private fun frac(x: Float) = x - floor(x)
    private fun mix(p: Float, q: Float, k: Float) = p + (q - p) * k.coerceIn(0f, 1f)

    override fun update(dt: Float, aspect: Float, g: ToyGfx) {
        desk.take()?.let { w = it; fresh = true; joy = 0f }
        if (desk.go && w.phase == TossPhase.READY) { w.start(); taps.set(0) }
        while (taps.get() > 0) { taps.decrementAndGet(); w.tap() }
        if (w.phase != TossPhase.READY) swing = -1f
        if (swing >= 0f) { swing += dt; if (!broke && swing > STRIKE) { broke = true; shatter(g) } } else broke = false
        w.step(dt)
        phase = w.phase; puffs = w.puffs; closing = if (w.phase == TossPhase.WIND && w.whiff < 0f) w.closing else 1f
        distance = if (w.phase == TossPhase.FLY || w.phase == TossPhase.STOP) w.distance() else 0
        air.speed = kotlin.math.sqrt(w.vx * w.vx + w.vy * w.vy); air.roll = w.rolling; air.radius = w.radius; air.pops = w.pops; air.down = w.down; air.missed = w.whiff >= 0f; air.star = record in 1 until distance; air.phase = w.phase
        // (l'état d'abord, les nouvelles ensuite : l'écran qui les entend le lit à jour)
        while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); show(e, g); heard.add(Heard(desk.playing, e)) }
        time += dt; joy = max(0f, joy - dt); squash = max(0f, squash - dt * 5f)

        // caméra : portrait serré au menu, puis le yéti et sa boule, puis la boule qui file
        val fly = w.phase == TossPhase.FLY || w.phase == TossPhase.STOP || w.phase == TossPhase.DONE; val ready = w.phase == TossPhase.READY
        play = if (fresh) (if (ready) 0f else 1f) else ease(play, if (ready) 0f else 1f, 3f, dt)
        val t = tan(FOV * PI.toFloat() / 360f); val gy = TossWorld.ground(w.x)
        fun fit(wide: Float, tall: Float) = max(wide / (2f * t * aspect), tall / (2f * t))
        val tx: Float; val ty: Float; val td: Float
        when {
            // le titre a le ciel pour lui : au-dessus du yéti debout, à sa droite couché
            ready && aspect < 1f -> { td = fit(3.9f, 8.45f); tx = -0.50f; ty = 1.50f + 0.062f * td * t * 2f }
            ready -> { td = fit(3.8f, 4.3f); tx = YETI_X + 0.215f * td * 2f * t * aspect; ty = 1.62f }
            !fly -> { tx = -0.15f; ty = 1.95f; td = fit(4.3f, 5.2f) }
            w.phase == TossPhase.FLY -> { val up = w.y - gy; tx = w.x + if (aspect < 1f) 0.9f else 2.2f; ty = gy + max(1.5f, up * 0.62f + 0.6f); td = fit(6.4f + up * 0.35f, 5.6f + up * 1.15f) }
            else -> { tx = w.x + 0.1f; ty = gy + 2.3f; td = fit(5.2f, 6.2f) }
        }
        // écran debout : le sujet descend un peu, le bas de l'image ne reste pas vide
        tall = aspect < 1f; val high = ty + if (tall && !ready) td * 0.05f else 0f
        val r = if (w.phase == TossPhase.FLY) 6.5f else 2.6f
        val lean = if (fly) -0.20f else 0.10f; side = if (fresh) lean else ease(side, lean, 4f, dt)
        if (fresh) { cx = tx; cy = high; cd = td }
        if (w.phase == TossPhase.BACK && from != TossPhase.BACK) { bx = cx; by = cy; bd = cd }
        from = w.phase
        if (w.phase == TossPhase.BACK) {
            // un seul geste, doux au départ et à l'arrivée, qui finit pile à sa place quelle que soit la distance
            val u = w.travel; val k = u * u * u * (u * (6f * u - 15f) + 10f); cx = bx + (tx - bx) * k; cy = by + (high - by) * k; cd = bd + (td - bd) * k
        } else if (!fresh) { cx = ease(cx, tx, r, dt); cy = ease(cy, high, if (fly) 4.5f else 3f, dt); cd = ease(cd, td, 2.4f, dt) }
        fresh = false
        val cam = g.cam; cam.fov = FOV; cam.at[0] = cx; cam.at[1] = cy; cam.at[2] = 0f
        cam.eye[0] = cx + cd * side + 0.15f * sin(time * 0.4f); cam.eye[1] = max(cy + cd * 0.13f, 1.3f); cam.eye[2] = cd * 0.985f; cam.solve(aspect); span = cd * t * aspect * 1.25f + 2f
        light(g); pose(dt, g); trail(dt, g)
    }

    private fun set(v: FloatArray, x: Float, y: Float, z: Float) { v[0] = x; v[1] = y; v[2] = z }
    private fun light(g: ToyGfx) {
        val l = g.light
        set(l.key, -0.50f, 0.72f, 0.55f); set(l.keyCol, 2.15f, 1.98f, 1.72f); set(l.rim, 0.7f, 0.3f, -0.6f); set(l.rimCol, 0.75f, 0.95f, 1.25f)
        set(l.sky, 0.52f, 0.72f, 1.08f); set(l.gnd, 0.62f, 0.70f, 0.86f); l.expo = 0.78f; l.shadowDark = 0.08f
        l.fog[0] = 0.62f; l.fog[1] = 0.84f; l.fog[2] = 1.10f; l.fog[3] = 0.0055f
        set(l.top, 0.13f, 0.45f, 0.93f); set(l.mid, 0.66f, 0.87f, 1.0f); set(l.low, 0.90f, 0.96f, 1.0f); l.horizon = -0.04f
        set(l.halo, -0.7f, 0.55f, -0.7f); l.halo[3] = 14f; l.haloCol[0] = 1f; l.haloCol[1] = 0.95f; l.haloCol[2] = 0.8f; l.haloCol[3] = 0.35f; l.veil[3] = 0f
        val fly = w.phase == TossPhase.FLY || w.phase == TossPhase.STOP || w.phase == TossPhase.DONE
        if (!snowy) dress(l)
        l.focus[0] = if (fly) w.x + 1f else 0.4f; l.focus[1] = 1f; l.focus[2] = 0f; l.reach = 6.5f; l.glow1 = 0.45f; l.glow2 = 0.5f; l.vignette = 0.10f
    }

    /** La lumière des autres lieux. */
    private fun dress(l: com.goodbrainrot.app.ui.toybox.ToyLight) = when (place) {
        TossPlace.SNOW -> {}
        TossPlace.FLOE -> {   // le soleil vient de se lever, rasant et rose
            set(l.key, -0.72f, 0.44f, 0.42f); set(l.keyCol, 2.45f, 1.72f, 1.30f); set(l.rim, 0.6f, 0.25f, -0.7f); set(l.rimCol, 1.10f, 0.80f, 0.85f); set(l.sky, 0.66f, 0.68f, 0.98f); set(l.gnd, 0.78f, 0.66f, 0.74f); l.shadowDark = 0.06f
            l.fog[0] = 1.02f; l.fog[1] = 0.80f; l.fog[2] = 0.78f; l.fog[3] = 0.0075f; set(l.top, 0.44f, 0.55f, 0.84f); set(l.mid, 0.99f, 0.80f, 0.76f); set(l.low, 1.0f, 0.87f, 0.76f)
            set(l.halo, -0.75f, 0.16f, -0.8f); l.halo[3] = 9f; l.haloCol[0] = 1f; l.haloCol[1] = 0.74f; l.haloCol[2] = 0.48f; l.haloCol[3] = 0.60f
        }
        TossPlace.BEACH -> {
            set(l.key, -0.46f, 0.80f, 0.46f); set(l.keyCol, 2.35f, 2.08f, 1.66f); set(l.rimCol, 0.90f, 0.90f, 0.85f); set(l.sky, 0.58f, 0.74f, 0.94f); set(l.gnd, 0.82f, 0.68f, 0.48f); l.shadowDark = 0.10f
            l.fog[0] = 0.74f; l.fog[1] = 0.90f; l.fog[2] = 0.97f; l.fog[3] = 0.0045f; set(l.top, 0.16f, 0.52f, 0.86f); set(l.mid, 0.62f, 0.86f, 0.96f); set(l.low, 0.92f, 0.96f, 0.95f); l.haloCol[2] = 0.68f; l.haloCol[3] = 0.42f
        }
        TossPlace.MOON -> {   // pas d'air : un soleil dur, un ciel presque noir, pas de brume
            set(l.key, -0.66f, 0.58f, 0.48f); set(l.keyCol, 2.75f, 2.60f, 2.35f); set(l.rim, 0.7f, 0.4f, -0.5f); set(l.rimCol, 0.34f, 0.46f, 0.80f); set(l.sky, 0.20f, 0.24f, 0.42f); set(l.gnd, 0.26f, 0.26f, 0.32f); l.shadowDark = 0.02f
            l.fog[0] = 0.10f; l.fog[1] = 0.11f; l.fog[2] = 0.20f; l.fog[3] = 0.0030f; set(l.top, 0.010f, 0.014f, 0.045f); set(l.mid, 0.028f, 0.038f, 0.105f); set(l.low, 0.055f, 0.070f, 0.170f); l.haloCol[3] = 0.16f; l.vignette = 0.16f
        }
    }

    private fun show(e: TossEvent, g: ToyGfx) {
        val fx = g.fx
        when (e) {
            is TossEvent.Hit -> { val x = TossWorld.START_X; val y = TossWorld.HIT_Y; joy = 1.6f
                repeat(22) { fx.emit(3, x, y, 0.2f, fx.rnd(-1f, 6f), fx.rnd(-1.5f, 4.5f), fx.rnd(-1f, 2f), fx.rnd(0.4f, 0.8f), fx.rnd(0.12f, 0.34f), 1f, 1f, 1f, 0f, 4f, 0.5f) }
                fx.burst((8 + 16 * e.quality).toInt(), x, y, 0.4f, 6f, 0.24f, 1f, 0.9f, 0.55f); fx.emit(2, x, y, 1.0f, 0f, 0f, 0f, 0.30f, 0.35f, 1f, 1f, 0.9f, 0.7f, 0f, 1.2f + 1.4f * e.quality) }
            is TossEvent.Bounce -> { squash = 0.5f + 0.5f * e.force; repeat((7 + 14 * e.force).toInt()) { fx.emit(3, e.x + fx.rnd(-0.4f, 0.4f), e.y + 0.1f, fx.rnd(0f, 0.6f), fx.rnd(-2f, 3f), fx.rnd(0.6f, 3.6f) * (0.5f + e.force), fx.rnd(-0.5f, 1.4f), fx.rnd(0.4f, 0.8f), fx.rnd(0.14f, 0.34f), dust[0], dust[1], dust[2], 0f, 6f * place.g / 12f, 0.5f) } }
            is TossEvent.Drum -> { squash = 1f; if (place == TossPlace.MOON) repeat(34) { val q = fx.rnd(0f, 6.28f); fx.emit(3, e.spot.x + 1.1f + cos(q) * 0.7f, 0.35f + TossWorld.ground(e.spot.x + 1.1f), 0.4f + sin(q) * 0.5f, cos(q) * fx.rnd(1f, 3.4f), fx.rnd(1.5f, 4.5f), sin(q) * 1.5f, fx.rnd(0.9f, 1.7f), fx.rnd(0.16f, 0.36f), dust[0], dust[1], dust[2], 0f, 2.6f, 0.4f) }
                else fx.burst(16, e.spot.x + 1.1f, 0.8f + TossWorld.ground(e.spot.x), 0.5f, 5f, 0.22f, 1f, 0.8f, 0.4f) }
            is TossEvent.Drift -> repeat(24) { fx.emit(3, w.x + fx.rnd(-0.6f, 1f), w.y, fx.rnd(0f, 0.7f), fx.rnd(-1f, 4f), fx.rnd(1f, 4.5f), fx.rnd(-0.6f, 1.6f), fx.rnd(0.5f, 1f), fx.rnd(0.2f, 0.45f), dust[0], dust[1], dust[2], 0f, 6f, 0.5f) }
            TossEvent.Puff -> repeat(14) { fx.emit(3, w.x - 0.3f, w.y - 0.2f, 0.2f, fx.rnd(-4f, -0.5f), fx.rnd(-3f, 0.5f), fx.rnd(-1f, 1f), 0.6f, fx.rnd(0.18f, 0.34f), 0.86f, 0.95f, 1f, 0f, 0f, 0.8f) }
            is TossEvent.Stop -> { joy = 3f; fx.confetti(if (e.farthest || w.throws.size == 1) 70 else 34, w.x, w.y + 1f, 0.6f, 8f, 0.12f) }
            else -> {}
        }
    }

    /** Le titre vole en éclats : givre et neige partent vers le haut. */
    private fun shatter(g: ToyGfx) { val fx = g.fx; val x = cx; val y = cy + 0.9f
        repeat(46) { fx.emit(3, x + fx.rnd(-1.4f, 1.2f), y + fx.rnd(-0.5f, 0.9f), fx.rnd(0.4f, 1.4f), fx.rnd(-1.5f, 5f), fx.rnd(-0.5f, 5f), fx.rnd(0f, 2f), fx.rnd(0.5f, 1.1f), fx.rnd(0.10f, 0.34f), 0.94f, 0.98f, 1f, 0f, 6f, 0.5f) }
        fx.burst(26, x, y, 1.2f, 7f, 0.20f, 0.75f, 0.94f, 1f) }

    private fun trail(dt: Float, g: ToyGfx) {
        if (w.phase != TossPhase.FLY) return
        crumb += dt * (6f + 1.6f * abs(w.vx)); val fx = g.fx
        while (crumb > 1f) { crumb -= 1f; val low = w.y - TossWorld.ground(w.x) < w.radius * 1.1f
            if (low) fx.emit(3, w.x - 0.2f, w.y - w.radius * 0.7f, 0.4f, -w.vx * 0.12f, fx.rnd(0.4f, 1.8f), fx.rnd(0f, 0.8f), 0.5f, fx.rnd(0.10f, 0.22f), dust[0], dust[1], dust[2], 0f, 4f, 0.5f)
            else {
                // un ruban de la couleur du lancer : la boule blanche se suit des yeux sur la neige blanche
                val c = FLAGS[w.throws.size % 3]; fun q(s: Int) = 0.25f + 0.75f * ((c shr s) and 255) / 255f
                val back = fx.rnd() * dt      // réparti sur le chemin fait depuis l'image d'avant : un ruban, pas des paquets
                fx.emit(3, w.x - 0.3f - w.vx * back + fx.rnd(-0.08f, 0.08f), w.y - w.vy * back + fx.rnd(-0.10f, 0.10f), -0.25f, w.vx * 0.04f, w.vy * 0.04f, 0f, 1.1f, fx.rnd(0.24f, 0.36f), q(16), q(8), q(0), 0f, 0f, -0.10f)
                if (fx.rnd() < 0.3f) fx.emit(1, w.x + fx.rnd(-0.3f, 0.3f), w.y + fx.rnd(-0.3f, 0.3f), 0.3f, w.vx * 0.15f, fx.rnd(-0.4f, 0.4f), 0f, 0.8f, 0.14f, 1f, 1f, 1f, 1f, 1.5f, 0f)
            } }
    }

    // ------------------------------------------------------------------ le yéti
    private fun pose(dt: Float, g: ToyGfx) {
        val r = rig; r.reset(); val t = time; val hit = swing; val ready = w.phase == TossPhase.READY && hit < 0f
        // 0 armé, 1 frappe, 1,7 fin de geste
        val s = when { hit >= 0f -> if (hit < STRIKE - 0.09f) 0f else if (hit < STRIKE) { val k = (hit - STRIKE + 0.09f) / 0.09f; k * k } else 1f + 0.7f * ((hit - STRIKE) / 0.24f).coerceAtMost(1f); w.phase == TossPhase.SWING -> { val k = w.t / TossWorld.SWING; k * k }; w.phase == TossPhase.FLY -> 1f + 0.7f * (w.t / 0.24f).coerceAtMost(1f); w.whiff >= 0f -> 1.7f * (w.whiff / 0.3f).coerceAtMost(1f); else -> 0f }
        val gather = if (hit >= 0f) (hit / 0.18f).coerceAtMost(1f) else if (w.phase == TossPhase.WIND) 1f - w.closing else 0f
        val chest = if (ready) -0.10f + 0.08f * sin(t * 0.8f) else if (s <= 0f) mix(-0.75f, -1.25f, gather) else if (s < 1f) mix(-1.25f, 0.95f, s) else mix(0.95f, 1.85f, (s - 1f) / 0.7f)
        val lift = if (ready) -0.32f + 0.03f * sin(t * 1.4f) else if (s <= 0f) mix(-0.15f, -0.35f, gather) else if (s < 1f) mix(-0.35f, -0.01f, s) else mix(-0.01f, -0.75f, (s - 1f) / 0.7f)
        val wrist = if (ready) -0.10f else if (s <= 0f) mix(-0.55f, -0.25f, gather) else if (s < 1f) mix(-0.25f, 1.50f, s) else mix(1.50f, 0.35f, (s - 1f) / 0.7f)
        val hard = s > 0f && s < 1.65f; val k = if (hard) 2600f else 130f; val d = if (hard) 80f else 13f
        val ch = toward(0, chest, k, d, dt); val li = toward(1, lift, k, d, dt); val wr = toward(2, wrist, k, d, dt)
        val whirl = if (w.whiff in 0f..0.8f) { val q = w.whiff / 0.8f; q * q * (3f - 2f * q) * 6.2832f } else 0f
        val hop = if (joy > 0f && w.phase != TossPhase.SWING) abs(sin(t * 8f)) * 0.16f * min(1f, joy) else 0f
        val br = 0.012f * sin(t * 2.3f)
        r.scale(TossArt.HIPS, 1f - br, 1f + br, 1f - br); r.rot(TossArt.HIPS, 0f, ch * 0.22f, 0.02f * sin(t * 1.1f)); r.rot(TossArt.CHEST, 0.05f, ch * 0.42f, 0f); r.rot(TossArt.ARMS, li, ch * 0.36f, 0f)
        r.rot(TossArt.WRIST, wr, 0f, toward(6, if (ready) -0.72f + 0.06f * sin(t * 1.7f) else if (s <= 0f) mix(0.88f, 0.98f, gather) else mix(0.95f, 0f, s * 1.6f), k, d, dt))
        for (i in 0..1) r.rot(TossArt.LEG + i, 0f, -ch * 0.15f, 0f)
        // la tête reste tournée vers la boule
        val face = if (ready) 0.12f * sin(t * 0.7f) - 0.12f else 0.35f; val look = if (ready) 0.03f * sin(t) else if (w.phase == TossPhase.WIND) -((w.y - 1.9f) * 0.16f).coerceIn(-0.25f, 0.40f) else -0.12f
        r.rot(TossArt.HEAD, toward(3, look, 90f, 12f, dt), toward(4, face - ch * 0.64f, 110f, 13f, dt), if (ready) 0.06f * sin(t * 1.2f) else 0f); r.solve()
        blink -= dt; if (blink < -0.16f) blink = g.fx.rnd(1.5f, 4f)
        twist = speed[0]
        Matrix.setIdentityM(root, 0); Matrix.translateM(root, 0, YETI_X, hop, 0f); Matrix.rotateM(root, 0, (if (ready) 14f else 36f) * mix(0.4f, 1f, play) + whirl * 57.3f, 0f, 1f, 0f)
        val sq = 1f - 0.05f * (if (hop > 0f && hop < 0.05f) 1f else 0f); Matrix.scaleM(root, 0, 1f / sq, sq, 1f / sq)
    }
    private fun yeti(g: ToyGfx, shadow: Boolean) {
        if (shadow && w.x > 9f || !shadow && !g.seesX(YETI_X, 0f, 2.6f)) return
        g.sway[0] = (-0.25f * twist * 0.25f + 0.10f * sin(time * 1.6f)).coerceIn(-0.9f, 0.9f); g.sway[1] = 0f; g.sway[2] = 0.05f * sin(time * 1.1f)
        g.fur(m[TMesh.YETI], root, rig, 0.19f, if (w.phase == TossPhase.READY) 18 else 13, 2.3f, 0.55f)
        rig.attach(a, root, TossArt.WRIST); Matrix.translateM(a, 0, TossArt.GRIP[0], TossArt.GRIP[1], TossArt.GRIP[2] + 0.02f); g.draw(m[TMesh.CLUB], a)
        if (shadow) return
        rig.attach(a, root, TossArt.HEAD); val down = if (blink < 0f) 1f - abs(blink + 0.08f) / 0.08f else 0f
        val gy = if (w.phase == TossPhase.WIND) ((w.y - 2f) * 0.22f).coerceIn(-0.35f, 0.4f) else 0.02f
        for (s in intArrayOf(1, -1)) {
            Matrix.translateM(b, 0, a, 0, s * TossArt.EYE[0], TossArt.EYE[1], TossArt.EYE[2]); Matrix.scaleM(b, 0, TossArt.EYE_R, TossArt.EYE_R, TossArt.EYE_R)
            g.eye[0] = 0.10f; g.eye[1] = gy; g.eye[2] = 0.95f; g.eye[3] = 0.72f; g.lid[0] = 0.62f; g.lid[1] = 0.67f; g.lid[2] = 0.75f; g.lid[3] = 1.15f - 1.75f * down; g.draw(m[TMesh.GLOBE], b)
        }
        val o = toward(5, if (w.whiff >= 0f) 0.7f else if (joy > 0f) 1f else 0f, 240f, 20f, 1f / 60f)
        if (o > 0.08f) { Matrix.translateM(b, 0, a, 0, 0f, 1.905f, mouthZ - 0.02f); Matrix.scaleM(b, 0, 0.17f, 0.24f * o, 0.4f); g.draw(m[TMesh.MOUTH], b) } else g.draw(m[TMesh.SMILE], a)
    }

    // ------------------------------------------------------------------ la boule, la piste
    private fun ball(g: ToyGfx) {
        if (w.phase == TossPhase.READY) { at(TossWorld.START_X - ASIDE, 0.74f + 0.03f * sin(time * 2f), 0.7f); Matrix.rotateM(a, 0, time * 14f, 0f, 1f, 0f); sc(a, 0.42f); g.draw(m[TMesh.BALL], a); return }
        if (w.whiff > 0.75f) return
        val s = w.radius * (if (w.phase == TossPhase.BACK && w.t < TossWorld.TRAVEL) 0f else if (w.phase == TossPhase.BACK) min(1f, (w.t - TossWorld.TRAVEL) / 0.25f) else 1f).coerceAtLeast(0.01f); val q = if (w.phase == TossPhase.FLY) 1f - 0.24f * squash * sin(squash * PI.toFloat()) else 1f
        at(w.x - (if (w.phase == TossPhase.WIND || w.phase == TossPhase.BACK) ASIDE * (1f - play) else 0f), w.y, if (w.phase == TossPhase.WIND || w.phase == TossPhase.BACK) 0.7f * (1f - play) else 0f); Matrix.scaleM(a, 0, 1f / q, q, 1f / q); Matrix.rotateM(a, 0, -w.spin * 57.3f % 360f, 0f, 0f, 1f); sc(a, s); g.draw(m[TMesh.BALL], a)
    }
    private fun at(x: Float, y: Float, z: Float) { Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, y, z) }
    private fun sc(q: FloatArray, s: Float) = Matrix.scaleM(q, 0, s, s, s)
    /** Assez près du milieu de l'image pour se voir (toute la largeur en paysage). */
    private fun near(x: Float, r: Float) = if (shade) abs(x - w.x) < 9f else abs(x - cx) < max(r, span)
    private var span = 0f; private var shade = false; private var tall = true

    private fun track(g: ToyGfx, shadow: Boolean) {
        // tremplin à ressort
        if (near(1f, 14f)) {
            val x = TossWorld.START_X - ASIDE * (1f - play); val z = 0.7f * (1f - play)
            at(x, 0f, z); val e = if (w.phase == TossPhase.WIND) 1f + 0.55f * sin(min(1f, w.t / 0.5f) * PI.toFloat() * 3f) * exp(-w.t * 6f) else 1f; Matrix.scaleM(a, 0, 1f, e, 1f); g.draw(m[TMesh.POPPER], a)
            at(x, 0.10f + 0.32f * e, z); g.draw(m[TMesh.PLATE], a)
        }
        for (s in w.spots) {
            if (!near(s.x, 13f)) continue; val mid = s.x + s.len / 2f; val gy = TossWorld.ground(mid)
            when (s.kind) {
                SpotKind.DRUM -> { at(mid, gy + 0.02f, 0f); val e = if (s.hit in 0f..1f) sin(s.hit * 26f) * exp(-s.hit * 6f) else 0f; Matrix.scaleM(a, 0, 1.12f, 1.05f - 0.4f * e, 1.12f); g.draw(m[TMesh.DRUM], a) }
                SpotKind.ICE -> if (!shadow) { at(mid, gy - 0.02f, 0.1f); Matrix.scaleM(a, 0, s.len * 0.55f, 0.05f, 1.35f); g.tint(when (place) { TossPlace.BEACH -> 0x6CCFCB; TossPlace.MOON -> 0x86B4E4; else -> 0x9FDBFF }); g.draw(m[TMesh.GLOBE], a) }
                SpotKind.DRIFT -> if (place == TossPlace.BEACH) castle(g, s, mid, gy) else { at(mid, gy - 0.05f, 0f); val f = if (s.hit >= 0f) max(0.45f, 1f - s.hit * 2f) else 1f; Matrix.scaleM(a, 0, 1.15f, 1.35f * f, 1.05f); g.draw(m[TMesh.MOUND], a) }
            }
        }
        val first = max(1, floor((cx - max(13f, span) - TossWorld.START_X) / w.rules.metre / w.rules.posts).toInt()); val last = ((cx + max(13f, span) - TossWorld.START_X) / w.rules.metre / w.rules.posts).toInt()
        for (i in first..last) {
            val n = i * w.rules.posts; val x = TossWorld.START_X + n * w.rules.metre; if (shadow && !near(x, 9f)) continue; val y = TossArt.height(x, POST_Z); val pass = w.phase == TossPhase.FLY && w.x > x && w.x < x + 4f
            at(x, y, POST_Z); Matrix.rotateM(a, 0, if (pass) 9f * sin((w.x - x) * 5f) else 0f, 0f, 0f, 1f); if (play < 0.03f) continue; sc(a, min(1f, play * 1.1f)); g.draw(m[TMesh.SIGN], a)
            if (!shadow) digits(g, n, a, 0f, 1.555f, 0.085f, 0.62f, true)
        }
        for ((i, x) in w.marks.withIndex()) if (near(x, 13f) && (i < w.marks.size - 1 || w.phase != TossPhase.FLY)) { at(x + 0.1f, TossArt.height(x, 1.3f), 1.3f); Matrix.rotateM(a, 0, 9f * sin(time * 2.4f + i), 0f, 1f, 0f); g.draw(m[TMesh.PENNANT], a); Matrix.scaleM(a, 0, 1f + 0.03f * sin(time * 5f + i), 1f, 1f + 0.35f * sin(time * 6.3f + i)); g.tint(FLAGS[i % 3]); g.draw(m[TMesh.CLOTH], a) }
        if (record > 0) { val x = TossWorld.START_X + record * w.rules.metre; if (near(x, 13f)) { at(x, TossWorld.ground(x) + 3.6f + 0.12f * sin(time * 2f), -1.2f); Matrix.rotateM(a, 0, time * 60f % 360f, 0f, 1f, 0f); sc(a, 0.55f); g.draw(m[TMesh.STAR], a); if (!shadow) g.sprite(x, TossWorld.ground(x) + 3.6f, -1.4f, 1.5f, 0, 1f, 0.85f, 0.4f, 0.4f) } }
    }
    /** Le château de sable : debout, puis en morceaux, puis un tas. */
    private fun castle(g: ToyGfx, s: Spot, mid: Float, gy: Float) {
        if (s.hit < 0f) { at(mid, gy - 0.02f, 0f); sc(a, 1.12f); g.draw(m[TMesh.MOUND], a); return }
        val u = s.hit; at(mid, gy - 0.05f, 0f); Matrix.scaleM(a, 0, 1f + 0.25f * min(1f, u * 3f), max(0.24f, 1f - u * 4f), 1.05f); g.draw(m[if (u < 0.16f) TMesh.MOUND else TMesh.HEAP], a); if (u > 3f) return
        for (i in 0 until 12) { val p = frac(i * 0.618f); val q = frac(i * 0.37f + 0.2f); val vy = 2.6f + 3.6f * q; val size = 0.10f + 0.13f * p; val land = (vy + kotlin.math.sqrt(vy * vy + 2f * 9f * 0.7f)) / 9f; val t = min(u, land); val x = mid - 0.5f + 1.1f * p + (0.8f + 3.4f * q) * t; val z = -0.5f + 1.3f * frac(i * 0.71f) * (1f + t)
            at(x, max(TossWorld.ground(x) + size * 0.6f, gy + 0.7f + vy * t - 4.5f * t * t), z); Matrix.rotateM(a, 0, 400f * t * (p - 0.5f) + i * 40f, 0.4f, 1f, 0.6f); Matrix.scaleM(a, 0, size, size * 0.85f, size * 0.95f); g.tint(0xEBC588); g.draw(m[TMesh.GLOBE], a) }
    }
    /** Nombre en chiffres de glace sous la neige, centré en (x, y, z) du repère [base], haut de [size] ; [burnt] : plats et sombres, brûlés dans le bois. */
    private fun digits(g: ToyGfx, number: Int, base: FloatArray, x: Float, y: Float, z: Float, size: Float, burnt: Boolean = false) {
        var n = number; var len = 1; var q = n; while (q >= 10) { q /= 10; len++ }
        val seen = IntArray(len); for (i in len - 1 downTo 0) { seen[i] = n % 10; n /= 10 }
        val gap = 0.065f; var all = -gap; for (d in seen) all += IceDigits.WIDE[d] + gap
        val cam = g.cam; val k = min(size, (if (burnt) 1.36f else 0.80f * 2f * cam.tanV * cam.aspect * (cam.eye[2] - z)) / all); var at = -all / 2f
        for ((i, d) in seen.withIndex()) { val wide = IceDigits.WIDE[d]; Matrix.translateM(c, 0, base, 0, x + (at + wide / 2f) * k, y + (if (burnt) 0f else 0.03f * k * sin(i * 2.1f + 1f)), z); at += wide + gap
            Matrix.scaleM(c, 0, k, k, if (burnt) 0.10f else k); if (burnt) g.tint(0x5A3018, 0.55f); g.draw(m[TMesh.DIGIT + d], c); if (!burnt) g.draw(m[TMesh.DIGIT_SNOW + d], c) }
    }

    override fun casters(g: ToyGfx) { shade = true; yeti(g, true); ball(g); track(g, true); trees(g, true); shade = false }

    private fun trees(g: ToyGfx, shadow: Boolean) {
        if (!snowy) { around(g, shadow); return }
        val n0 = floor((cx - 30f) / 3.1f).toInt(); val n1 = floor((cx + 34f) / 3.1f).toInt()
        for (i in n0..n1) {
            val h = frac(i * 0.618034f); val q = frac(i * 0.3819f + 0.2f); val z = -5.2f - 15f * h; val x = i * 3.1f + 2.2f * q; if (if (shadow) z < -7f || !near(x, 9f) else !g.seesX(x, z, 2.2f)) continue
            if (i % 7 == 3) { at(x, TossArt.height(x, -3.6f), -3.6f); Matrix.rotateM(a, 0, i * 77f, 0f, 1f, 0f); g.draw(m[if (i % 2 == 0) TMesh.STUMP else TMesh.MOUND], a); continue }
            at(x, TossArt.height(x, z) - 0.1f, z); Matrix.rotateM(a, 0, i * 71f, 0f, 1f, 0f); Matrix.rotateM(a, 0, 0.8f * sin(time * 0.9f + i), 0f, 0f, 1f); val low = under(g, x, z, 5.1f * (0.8f + 0.55f * q)); if (low < 0.2f) continue; sc(a, (0.8f + 0.55f * q) * low); g.draw(m[(if (z < -10f || shadow) TMesh.FAR_FIR else TMesh.FIR) + (i and 1)], a)
            if (!shadow && z < -7f) lay(g, x + 0.7f * low, z - 0.2f, 2.0f * low, 1.2f * low, 0.10f, 0.25f, 0.42f, 0.72f, 0.28f)
        }
    }

    /** Hauteur du sol d'un lieu, loin de la piste. */
    private fun land(x: Float, z: Float) = when (place) { TossPlace.BEACH -> PlaceArt.beach(x, z); TossPlace.MOON -> PlaceArt.moon(x, z); else -> TossArt.height(x, z) }
    private fun put(g: ToyGfx, mesh: Int, x: Float, z: Float, turn: Float, size: Float, down: Float, lean: Float = 0f) { val low = if (place == TossPlace.MOON || mesh == TMesh.STUMP || mesh == TMesh.MOUND) 1f else under(g, x, z, 5f * size); if (low < 0.25f) return; at(x, land(x, z) - down, z); Matrix.rotateM(a, 0, turn, 0f, 1f, 0f); if (lean != 0f) Matrix.rotateM(a, 0, lean, 0f, 0f, 1f); sc(a, size * low); g.draw(m[mesh], a) }
    /** Sur l'écran de départ, le décor haut de [size] reste sous le titre ; il reprend sa taille quand la partie commence. */
    private fun under(g: ToyGfx, x: Float, z: Float, size: Float): Float {
        if (play > 0.995f) return 1f; val c = g.cam; val t = tan(FOV * PI.toFloat() / 360f); val d = c.eye[2] - z; val sx = (x - c.eye[0] - (c.at[0] - c.eye[0]) * d / c.eye[2]) / (d * t * c.aspect.coerceAtLeast(0.1f))
        val y = c.eye[1] + d * ((c.at[1] - c.eye[1]) / c.eye[2] + (if (tall) 0.20f else if (sx < -0.25f) 0.58f else -0.04f) * t); return mix(((y - land(x, z)) / size).coerceIn(0f, 1f), 1f, play)
    }
    private fun dim(g: ToyGfx, x: Float, z: Float, w: Float) {
        if (play < 0.995f && place != TossPlace.MOON && under(g, x, z, 5f) < 0.45f) return
        when (place) { TossPlace.BEACH -> lay(g, x + 0.5f * w, z - 0.1f, w, w * 0.55f, 0.06f, 0.52f, 0.36f, 0.20f, 0.30f); TossPlace.FLOE -> lay(g, x + 0.6f * w, z - 0.1f, w * 1.3f, w * 0.55f, 0.06f, 0.46f, 0.42f, 0.70f, 0.30f); else -> lay(g, x + 0.5f * w, z - 0.1f, w * 1.1f, w * 0.5f, 0.05f, 0.06f, 0.06f, 0.12f, 0.45f) }
    }
    /** Une ombre couchée sur la pente : posée à plat, elle se verrait par la tranche, comme un trait. */
    private fun lay(g: ToyGfx, x: Float, z: Float, sx: Float, sz: Float, up: Float, r: Float, v: Float, b: Float, a: Float) { val e = 0.6f
        g.decal(x, land(x, z) + up, z, sx, sz, 5, r, v, b, a, 0f, (land(x + e, z) - land(x - e, z)) / (2f * e), (land(x, z + e) - land(x, z - e)) / (2f * e)) }
    /** Ce qui borde la piste ailleurs que dans la neige. */
    private fun around(g: ToyGfx, shadow: Boolean) {
        val step = 4.6f
        for (i in floor((cx - 34f) / step).toInt()..floor((cx + 38f) / step).toInt()) {
            val h = frac(i * 0.618034f); val q = frac(i * 0.3819f + 0.2f); val x = i * step + 2.6f * q; fun hid(z: Float, r: Float) = if (shadow) z < -7f || !near(x, 9f) else !g.seesX(x, z, r)
            when (place) {
                TossPlace.FLOE -> {
                    if (i.mod(6) == 2) { // des manchots en rang ; ils sautent quand la boule passe
                        if (hid(-3.5f, 3f)) continue
                        for (k in 0..4) { val px = x + (k - 2) * 0.82f; val pz = -3.5f - 0.10f * k; val d = w.x - px; val hop = if (w.phase == TossPhase.FLY && d in -0.5f..3.5f) abs(sin((d + 0.5f) * 2.6f)) * 0.55f else 0f; val look = ((w.x - px) * 8f).coerceIn(-55f, 55f); if (!shadow) dim(g, px, pz, 0.42f); at(px, land(px, pz) + hop, pz); Matrix.rotateM(a, 0, look, 0f, 1f, 0f); Matrix.rotateM(a, 0, 4f * sin(time * 2.1f + k * 1.3f + i), 0f, 0f, 1f); sc(a, 0.92f + 0.10f * frac(k * 0.37f + h)); g.draw(m[TMesh.STUMP], a) }
                    } else if (i.mod(3) == 0) { val z = -8.5f - 6f * h; if (hid(z, 3f)) continue; if (!shadow) dim(g, x, z, 2.6f); put(g, if (z < -11f) TMesh.FAR_FIR else TMesh.FIR, x, z, -30f + 40f * q, 1.0f + 0.45f * h, 0.05f) }
                    else { val z = -6.8f - 14f * h; if (hid(z, 3.4f)) continue; if (!shadow) dim(g, x, z, 2.6f); put(g, if (z < -10f) TMesh.FAR_FIR + 1 else TMesh.FIR + 1, x, z, i * 71f, 0.75f + 0.7f * q, 0.15f) }
                }
                TossPlace.BEACH -> {
                    if (i.mod(4) == 1) { val z = -3.9f; if (hid(z, 2.4f)) continue; if (!shadow) dim(g, x + 0.3f, z, 1.5f); put(g, TMesh.FIR + 1, x, z, i * 47f, 1f, 0f, 2f * sin(time * 0.8f + i)) }
                    else if (i.mod(4) == 3) { val z = -4.2f; if (hid(z, 1.4f)) continue; if (!shadow) dim(g, x, z, 1.2f); put(g, if (q < 0.5f) TMesh.MOUND else TMesh.STUMP, x, z, -20f + 40f * h, if (q < 0.5f) 0.9f else 1.3f, 0f) }
                    else { val z = min(-4.6f, PlaceArt.shore(x) + 1.3f); if (hid(z, 3f)) continue; if (!shadow) dim(g, x, z, 1.8f); put(g, if (h < 0.5f) TMesh.FIR else TMesh.FAR_FIR, x, z, i * 71f, 0.85f + 0.3f * q, 0.05f, 1.2f * sin(time * 0.9f + i)) }
                }
                else -> {
                    if (abs(x) < 5.5f) continue // rien derrière sa tête : un rocher lui ferait des oreilles
                    if (i.mod(9) == 4) { val z = -6.2f; if (hid(z, 2f)) continue; if (!shadow) dim(g, x, z, 2.0f); put(g, TMesh.STUMP, x, z, 20f + 30f * h, 1.25f, 0f) }
                    else { val z = -4.4f - 15f * h; if (hid(z, 1.6f) || abs(land(x, z - 0.7f) - land(x, z + 0.7f)) > 0.45f) continue /* pas sur une pente raide : il aurait l'air de flotter */; if (!shadow) dim(g, x, z, 1.1f); put(g, (if (z < -9f) TMesh.FAR_FIR else TMesh.FIR) + (i and 1), x, z, i * 71f, 0.45f + 0.8f * q * q, 0.1f) }
                }
            }
        }
    }

    /** Premier plan : quelques bosses de neige et de jeunes sapins, plus près que la piste. */
    private fun front(g: ToyGfx) {
        val k = if (tall) 1f else 0.42f
        for (i in floor((cx - 14f) / 4.3f).toInt()..floor((cx + 14f) / 4.3f).toInt()) {
            val h = frac(i * 0.618034f + 0.4f); val z = (3.4f + 3.6f * h) * k; val x = i * 4.3f + 2f * frac(i * 0.37f); if (abs(x) < 2.8f || !snowy && x < 0f || !g.seesX(x, z, 1.4f)) continue; val fir = snowy && i % 3 == 1; val wide = if (fir) 0.5f else 1f
            val y = land(x, z); if (snowy) g.decal(x + 0.25f, y + 0.06f, z - 0.05f, (1.3f * k + 0.3f) * wide, (0.7f * k + 0.2f) * wide, 5, 0.30f, 0.45f, 0.75f, 0.30f) else dim(g, x, z, 1.1f * k + 0.3f)
            if (fir) { at(x, y - 0.05f, z); Matrix.rotateM(a, 0, i * 50f, 0f, 1f, 0f); Matrix.rotateM(a, 0, 1.4f * sin(time * 1.3f + i), 0f, 0f, 1f); sc(a, (0.20f + 0.08f * h) * (0.6f + 0.4f * k)); g.draw(m[TMesh.FAR_FIR + (i and 1)], a) }
            else { at(x, y - 0.12f, z); Matrix.rotateM(a, 0, i * 77f, 0f, 1f, 0f); sc(a, (0.55f + 0.5f * h) * (0.5f + 0.5f * k)); g.draw(m[if (snowy) TMesh.MOUND else TMesh.HEAP], a) }
        }
    }

    override fun main(g: ToyGfx) {
        yeti(g, false)
        g.grain[0] = 0.05f; g.grain[1] = 0.9f; g.grain[2] = 5f; g.grain[3] = 0.55f; if (place == TossPlace.BEACH) java.util.Arrays.fill(g.grain, 0f); ball(g)
        g.grain[0] = 0.045f; g.grain[1] = 0.33f; g.grain[2] = 2.6f; g.grain[3] = 0.85f
        val k0 = floor((cx - 45f) / TossWorld.PERIOD_X).toInt(); val k1 = floor((cx + 50f) / TossWorld.PERIOD_X).toInt()
        for (k in k0..k1) { val mid = (k + 0.5f) * TossWorld.PERIOD_X; if (!g.seesX(mid, -26f, TossWorld.PERIOD_X / 2f) && !g.seesX(mid, 0f, TossWorld.PERIOD_X / 2f)) continue; at(k * TossWorld.PERIOD_X, 0f, 0f); g.draw(m[TMesh.GROUND], a) }
        java.util.Arrays.fill(g.grain, 0f)
        track(g, false); trees(g, false); front(g)
        // l'anneau qui se referme sur le bon moment
        if (w.phase == TossPhase.WIND && w.whiff < 0f) {
            val q = w.closing; val on = abs(w.t - w.sweet) < w.rules.window * 0.6f; val x = TossWorld.START_X; val y = TossWorld.HIT_Y
            g.sprite(x, y, 0.95f, 0.60f, 2, 1f, 1f, 1f, 0.75f, 0.2f)
            if (w.t < w.sweet + 0.05f) g.sprite(x, y, 0.96f, 0.60f + 0.58f * q, 2, if (on) 0.55f else 1f, if (on) 1f else 0.85f, if (on) 0.55f else 0.35f, 0.9f * (1f - q * 0.7f), 0.2f)
            if (on) g.sprite(x, y, 0.9f, 1.15f, 0, 0.7f, 1f, 0.6f, 0.5f)
        }
        if (w.phase == TossPhase.FLY) { val y = TossWorld.ground(w.x) + 0.08f; val up = (w.y - y).coerceIn(0f, 9f); g.decal(w.x, y, 0f, w.radius * (1f + up * 0.08f), w.radius * 0.7f, 5, 0.16f, 0.30f, 0.62f, 0.5f - up * 0.04f) }
        // le nombre surgit au-dessus de la boule
        if (w.phase == TossPhase.STOP || w.phase == TossPhase.DONE) {
            val p = if (w.phase == TossPhase.DONE) 1f else { val e = (w.t / 0.7f).coerceAtMost(1f); 1f + 2.2f * (e - 1f) * (e - 1f) * (e - 1f) + 1.2f * (e - 1f) * (e - 1f) }
            at(w.x, w.y + w.radius + 2.35f + 0.07f * sin(time * 2.4f), 0.5f); Matrix.rotateM(a, 0, -9f + 6f * sin(time * 1.6f), 0f, 1f, 0f); sc(a, max(0.01f, p)); digits(g, w.throws.lastOrNull() ?: 0, a, 0f, 0f, 0f, 1.75f)
        }
        // flocons
        val cam = g.cam; if (place == TossPlace.BEACH || place == TossPlace.MOON) return
        for (i in 0 until 70) { val z = -6f + 11f * frac(i * 0.271f); val sp = 0.5f + 0.5f * frac(i * 0.77f); val vx = frac(i * 0.6180f - cam.at[0] * 0.055f + 0.02f * sin(time * 0.7f + i)); val vy = frac(i * 0.3527f - time * 0.055f * sp - cam.at[1] * 0.06f)
            g.sprite(cam.at[0] + (vx - 0.5f) * 18f, cam.at[1] + (vy - 0.5f) * 16f, z, 0.030f + 0.035f * frac(i * 0.43f), 6, 1f, 1f, 1f, 0.85f, 0f) }
    }

    override fun far(g: ToyGfx) {
        if (place == TossPlace.MOON) {
            for (i in 0 until 90) { val x = cx + (frac(i * 0.6180f - cx * 0.0015f) - 0.5f) * 150f; val y = -2f + 62f * frac(i * 0.3527f); g.sprite(x, y, -70f, (0.10f + 0.22f * frac(i * 0.77f) * frac(i * 0.43f)) * (1f + 0.25f * sin(time * 1.7f + i * 2f)), 0, 1f, 0.97f, 0.90f, 0.9f) }
            val ex = cx + (if (tall) 4.1f else 15f) - ((cx * 0.05f) % 3f); val ey = if (tall) 14.4f else 10.4f; val er = if (tall) 5.2f else 6.4f
            at(ex, ey, -50f); Matrix.rotateM(a, 0, 18f, 0f, 0f, 1f); Matrix.rotateM(a, 0, 200f + time * 1.1f, 0f, 1f, 0f); sc(a, er); g.draw(m[TMesh.EXTRA], a); g.sprite(ex, ey, -52f, er * 1.55f, 0, 0.35f, 0.62f, 1f, 0.55f)
        }
        if (place == TossPlace.BEACH) { at(cx, -0.75f, -150f); Matrix.scaleM(a, 0, 260f, 0.5f, 126f); g.tint(0x2FA9C2); g.draw(m[TMesh.GLOBE], a) }
        val n0 = floor((cx * 0.8f - 60f) / 13f).toInt(); val n1 = floor((cx * 0.8f + 60f) / 13f).toInt()
        for (i in n0..n1) { val h = frac(i * 0.618f); val x = i * 13f + 5f * h + cx * 0.2f; if (place == TossPlace.BEACH && i.mod(3) != 0) continue
            at(x, if (snowy) -1.5f + 1f * h else -0.9f, -46f - 14f * frac(i * 0.37f)); Matrix.rotateM(a, 0, if (snowy) i * 53f else -18f + 36f * h, 0f, 1f, 0f); sc(a, if (snowy) 2.1f + 1.7f * h else 1.3f + 0.9f * h); g.draw(m[TMesh.PEAK], a) }
        if (place == TossPlace.MOON) return
        // nuages de coton ; à l'aube, le soleil rasant les allume par-dessous
        val dawn = place == TossPlace.FLOE
        for (i in 0 until 7) { val x = cx + (frac(i * 0.618f - cx * 0.004f + time * 0.0016f) - 0.5f) * 90f; val y = 13f + 9f * frac(i * 0.37f); for (k in -1..1) g.sprite(x + k * 2.6f, y - abs(k) * 0.5f, -52f, 3.2f - abs(k) * 0.8f, 3, if (dawn) 1.9f else 1f, if (dawn) 1.5f else 1f, if (dawn) 1.42f else 1f, if (dawn) 0.55f else 0.75f, 0f) }
    }

    private companion object { const val FOV = 34f; /** L'instant où le gourdin touche le titre. */ const val STRIKE = 0.30f; const val YETI_X = -0.95f; const val POST_Z = -2.1f; /** Au menu, le tremplin attend plus près du yéti, dans l'image. */ const val ASIDE = 0.80f; val FLAGS = intArrayOf(0xFF5C86, 0x2F8DF5, 0xFF9A2E) }
}
