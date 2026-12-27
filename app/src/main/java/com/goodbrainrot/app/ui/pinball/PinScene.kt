package com.goodbrainrot.app.ui.pinball

import android.opengl.Matrix
import com.goodbrainrot.app.ui.toybox.ToyGfx
import com.goodbrainrot.app.ui.toybox.ToyMesh
import com.goodbrainrot.app.ui.toybox.ToyScene
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * La table en 3D. Fait avancer [PinWorld] sur le fil OpenGL et le raconte à l'interface par [heard] ; les doigts n'écrivent
 * que dans des variables volatiles, lues au début de l'image : un batteur répond donc dès l'image suivante.
 */
internal class PinScene(private val theme: PinTheme, private val rules: PinRules) : ToyScene {
    @Volatile private var pending: PinWorld? = null
    /** Les deux moitiés de l'écran sous les doigts, et le ressort. */
    @Volatile var leftDown = false
    @Volatile var rightDown = false
    @Volatile var pullDown = false
    /** Faux : la table attend, un peu plus loin, derrière l'accueil. */
    @Volatile var playing = false
    /** Part de l'écran prise en haut par les compteurs. */
    @Volatile var top = 0.10f
    val heard = ConcurrentLinkedQueue<PinEvent>()
    // ce que l'affichage lit
    @Volatile var score = 0; private set
    @Volatile var left = rules.balls; private set
    @Volatile var multiplier = 1; private set
    @Volatile var saver = false; private set
    @Volatile var waiting = true; private set
    /** Vitesse de la bille la plus rapide qui roule, pour le bruit de roulement. */
    @Volatile var rolling = 0f; private set

    private var w = PinWorld(PinTable.of(theme, rules), rules, System.nanoTime())
    private val table get() = w.table
    fun again() { pending = PinWorld(PinTable.of(theme, rules), rules, System.nanoTime()) }

    private lateinit var m: List<ToyMesh>
    override fun build() = PinArt.jobs(w.table)
    override fun ready(m: List<ToyMesh>) { this.m = m }

    private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16)
    private var t = 0f; private var near = 0f; private var fresh = true; private var pulled = false
    private val bump = FloatArray(table.bars.count { it.role == Role.BUMPER }); private val bumpV = FloatArray(bump.size)
    private val sling = FloatArray(2); private val star = FloatArray(table.targets.size); private val lane = FloatArray(table.lanes.size)
    private var lid = 0f; private var lidV = 0f; private var shake = 0f; private var wake = 0f; private var glow = 0f; private var party = 0f; private var spout = 0f; private var kick = 0f
    /** Les engrenages et les aiguilles tournent toujours ; un choc, ou la montre ouverte, les emballe. */
    private val turn = FloatArray(bump.size); private val turnV = FloatArray(bump.size); private var hands = 0f; private var handsV = 0f
    private val tints = when (theme) { PinTheme.LAGOON -> intArrayOf(0xFFFFFF, 0xFFD9B0, 0xFFC4DC); PinTheme.GREENHOUSE -> intArrayOf(0xFFFFFF, 0xFFA88E, 0xFFA88E, 0xFFFFFF); PinTheme.WORKSHOP -> intArrayOf(0xFFFFFF, 0xFFC8A4, 0xE4E2EA) }
    private val bumpers = table.bars.filter { it.role == Role.BUMPER }; private val slings = table.bars.filter { it.role == Role.SLING }

    private fun ease(x: Float, to: Float, r: Float, dt: Float) = x + (to - x) * (1f - exp(-r * dt))

    override fun update(dt: Float, aspect: Float, g: ToyGfx) {
        pending?.let { w = it; pending = null; pulled = false }
        t += dt
        if (playing) {
            // au couloir, n'importe quel doigt tire le ressort ; sinon chaque moitié de l'écran lève son batteur
            val pull = pullDown && w.waiting
            if (pull) w.pulling = true else if (pulled) w.release()
            pulled = pull
            w.flip(-1, leftDown); w.flip(1, rightDown)
            w.step(dt)
        }
        score = w.score; left = w.left; multiplier = w.multiplier; saver = w.saver > 0f; waiting = w.waiting
        rolling = w.balls.maxOfOrNull { if (it.held > 0f) 0f else it.speed } ?: 0f
        while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); show(e, g); heard.add(e) }
        springs(dt)
        camera(aspect, dt, g); light(g)
    }

    private fun springs(dt: Float) {
        val h = dt.coerceAtMost(0.03f)
        for (i in bump.indices) { bumpV[i] += (-bump[i] * 620f - bumpV[i] * 17f) * h; bump[i] += bumpV[i] * h }
        for (i in turn.indices) { turnV[i] = ease(turnV[i], 26f, 1.6f, dt); turn[i] = (turn[i] + turnV[i] * h * (if (i % 2 == 0) 1f else -1f)) % 360f }
        handsV = ease(handsV, if (w.open || wake > 0.3f) 420f else 9f, 2.5f, dt); hands = (hands + handsV * h) % 4320f
        for (i in 0..1) sling[i] = ease(sling[i], 0f, 14f, dt)
        for (i in star.indices) star[i] = ease(star[i], if (w.lit[i]) 1f else 0f, 9f, dt)
        for (i in lane.indices) lane[i] = ease(lane[i], if (w.lanes[i]) 1f else 0f, 9f, dt)
        lidV += ((if (w.open) 1f else 0f) - lid) * 90f * h - lidV * 11f * h; lid += lidV * h
        shake = ease(shake, 0f, 9f, dt); wake = ease(wake, if (w.awake > 0f) 1f else 0f, 3f, dt); glow = ease(glow, 0f, 2.2f, dt); party = max(0f, party - dt); spout = max(0f, spout - dt); kick = ease(kick, 0f, 12f, dt)
    }

    private fun show(e: PinEvent, g: ToyGfx) {
        val fx = g.fx
        when (e) {
            is PinEvent.Bumper -> { bumpV[e.id] = if (theme == PinTheme.WORKSHOP) 3f else 7.5f; turnV[e.id] = 900f; glow = max(glow, 0.45f); val s = bumpers[e.id]; fx.emit(2, s.x1, 0.6f, -s.y1, 0f, 0f, 0f, 0.32f, 0.55f, 1f, 0.72f, 0.62f, 0.8f, 0f, 3.2f); fx.burst(5, e.x, 0.6f, -e.y, 2.4f, 0.13f, 1f, 0.86f, 0.70f) }
            is PinEvent.Sling -> sling[e.id] = 1f
            is PinEvent.Target -> { val s = table.targets[e.id]; fx.burst(9, s.x1, 0.6f, -s.cy, 2.6f, 0.16f, 1f, 0.80f, 0.45f) }
            PinEvent.Open -> { val s = table.bowl; fx.burst(22, s.x1, 0.8f, -s.y1, 4f, 0.18f, 1f, 0.92f, 0.85f); glow = 1f }
            PinEvent.Bowl -> lidV += 1.6f
            is PinEvent.Lane -> { val s = table.lanes[e.id]; bubbles(g, s.x, s.y, 6) }
            is PinEvent.Multiplier -> { for (s in table.lanes) bubbles(g, s.x, s.y, 7); glow = 1f }
            PinEvent.Swallow -> { val s = table.bowl; bubbles(g, s.x1, s.y1, 16); shake = 0.5f }
            is PinEvent.Pearl -> { val s = table.bowl; fx.burst(10, s.x1, 0.7f, -s.y1, 3.6f, 0.17f, 1f, 0.93f, 0.90f); lidV += 2.5f }
            is PinEvent.Jackpot -> { val s = table.bowl; fx.confetti(40, s.x1, 1f, -s.y1, 6.5f, 0.13f) }
            is PinEvent.Behind -> { val s = table.behind; bubbles(g, s.x, s.y, 8); shake = 0.35f }
            PinEvent.Wake -> { party = if (theme == PinTheme.LAGOON) 3.2f else 7f; spout = 3f; glow = 1f; val s = table.sleeper[0]; fx.confetti(90, s.cx, 1.8f, -s.cy, 8f, 0.14f) }
            is PinEvent.Rescue -> { val s = table.outs[e.id]; bubbles(g, s.x, s.y, 14) }
            PinEvent.Saved -> glow = max(glow, 0.6f)
            is PinEvent.Launch -> kick = 1f
            else -> {}
        }
    }
    /** Ce qui s'échappe d'un endroit touché : des bulles au lagon, des lucioles dans la serre, des étincelles de laiton à l'atelier. */
    private fun bubbles(g: ToyGfx, x: Float, y: Float, n: Int) { val fx = g.fx
        if (theme == PinTheme.GREENHOUSE) { repeat(n) { fx.emit(0, x + fx.rnd(-0.3f, 0.3f), 0.4f, -y + fx.rnd(-0.3f, 0.3f), fx.rnd(-0.9f, 0.9f), fx.rnd(0.6f, 1.8f), fx.rnd(-0.9f, 0.9f), fx.rnd(0.8f, 1.6f), fx.rnd(0.12f, 0.22f), 1f, 0.88f, 0.46f, 1f, -0.3f) }; return }
        if (theme == PinTheme.WORKSHOP) { fx.burst(n, x, 0.4f, -y, 2.6f, 0.13f, 1f, 0.82f, 0.48f); return }
        repeat(n) { fx.emit(2, x + fx.rnd(-0.35f, 0.35f), 0.2f, -y + fx.rnd(-0.35f, 0.35f), fx.rnd(-0.3f, 0.3f), fx.rnd(1.2f, 2.8f), fx.rnd(-0.3f, 0.3f), fx.rnd(0.5f, 1.0f), fx.rnd(0.07f, 0.17f), 0.80f, 0.98f, 0.95f, 0.5f, -0.6f, 0.2f) } }

    // ------------------------------------------------------------------ caméra et lumière
    private val seen = FloatArray(4)
    /**
     * Toute la table à l'écran, dans tous les formats : debout, on la regarde de haut, d'autant plus que l'écran est étroit ; couchée, de plus bas, et la
     * perspective la raccourcit. La distance est cherchée pour que les bords tiennent sous les compteurs.
     */
    private fun camera(aspect: Float, dt: Float, g: ToyGfx) {
        near = if (fresh) (if (playing) 1f else 0f) else ease(near, if (playing) 1f else 0f, 2.4f, dt); fresh = false
        val cam = g.cam; cam.fov = 30f; cam.near = 4f; cam.far = 160f
        val wide = ((aspect - 0.6f) / 0.9f).coerceIn(0f, 1f); val tall = ((0.62f - aspect) / 0.16f).coerceIn(0f, 1f); val tilt = (62f - 21f * wide + 13f * tall) * PI.toFloat() / 180f
        val hi = 1f - 2f * (top * near + 0.03f); val lo = -0.975f; val side = 0.985f
        val tv = tan(cam.fov * PI.toFloat() / 360f); val sn = sin(tilt); val cs = cos(tilt)
        var z0 = 16f; var z1 = 130f; var mid = -8f
        repeat(16) {
            val d = (z0 + z1) / 2f
            // pour cette distance, on centre d'abord en hauteur, puis on regarde si tout tient
            var u = -16f; var v = 0f
            repeat(12) { val q = (u + v) / 2f; bounds(q, d, sn, cs, tv, aspect); if (seen[1] + seen[0] > hi + lo) v = q else u = q }
            mid = (u + v) / 2f; bounds(mid, d, sn, cs, tv, aspect)
            if (seen[1] <= hi && seen[0] >= lo && seen[2] <= side) z1 = d else z0 = d
        }
        val d = z1 * (1f + (0.08f + 0.22f * wide) * (1f - near)); val push = 0.10f * kick
        cam.at[0] = (0.25f * (1f - wide) * sin(t * 0.31f) - 0.8f * wide) * (1f - near); cam.at[1] = 0f; cam.at[2] = mid - push
        cam.eye[0] = cam.at[0] + sin(t * 0.23f) * (2.0f - 1.1f * wide) * cs * (1f - near) + shake * 0.12f * sin(t * 60f); cam.eye[1] = d * sn; cam.eye[2] = mid + d * cs
        cam.solve(aspect)
    }
    /** Les bords de la table à l'écran, vus à la distance [d] du point [mid] : bas, haut, plus grand écart de côté. */
    private fun bounds(mid: Float, d: Float, sn: Float, cs: Float, tv: Float, aspect: Float) {
        seen[0] = 9f; seen[1] = -9f; seen[2] = 0f
        fun p(x: Float, y: Float, z: Float) { val dz = z - mid; val depth = d - y * sn - dz * cs; val h = (y * cs - dz * sn) / (depth * tv); val s = abs(x) / (depth * tv * aspect); seen[0] = min(seen[0], h); seen[1] = max(seen[1], h); seen[2] = max(seen[2], s) }
        p(6f, 0.9f, 2.2f); p(6f, -0.6f, 2.2f); p(6f, 0.9f, -14f); p(0f, 0.95f, -20f)
    }

    private fun light(g: ToyGfx) {
        val l = g.light
        set(l.top, 0.10f, 0.09f, 0.15f); set(l.mid, 0.17f, 0.12f, 0.17f); set(l.low, 0.12f, 0.08f, 0.10f); l.horizon = 0f; l.haloCol[3] = 0f; l.veil[3] = 0f
        set(l.key, -0.45f, 0.95f, 0.30f); set(l.keyCol, 1.90f, 1.62f, 1.34f); set(l.rim, 0.7f, 0.35f, -0.6f); set(l.rimCol, 0.55f, 0.62f, 0.95f)
        val p = 1f + 0.10f * glow; if (theme == PinTheme.LAGOON) set(l.sky, 0.46f * p, 0.52f * p, 0.66f * p) else set(l.sky, 0.54f * p, 0.50f * p, 0.58f * p); set(l.gnd, 0.42f, 0.32f, 0.36f); l.expo = 0.80f; l.shadowDark = 0.30f; l.fog[3] = 0f
        l.focus[0] = 0f; l.focus[1] = 0f; l.focus[2] = -8.8f; l.reach = 12.2f; l.glow1 = 0.45f; l.glow2 = 0.55f; l.vignette = 0.55f
    }
    private fun set(v: FloatArray, x: Float, y: Float, z: Float) { v[0] = x; v[1] = y; v[2] = z }

    // ------------------------------------------------------------------ dessin
    private fun at(x: Float, y: Float, z: Float, yaw: Float = 0f, s: Float = 1f): FloatArray { Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, y, z); if (yaw != 0f) Matrix.rotateM(a, 0, yaw, 0f, 1f, 0f); if (s != 1f) Matrix.scaleM(a, 0, s, s, s); return a }
    private fun part(p: PinPart) = m[p.ordinal]

    override fun casters(g: ToyGfx) { g.draw(part(PinPart.FRAME), at(0f, 0f, 0f)); pieces(g, true) }
    override fun far(g: ToyGfx) { g.draw(part(PinPart.ROOM), at(0f, 0f, 0f)) }
    override fun main(g: ToyGfx) { val o = at(0f, 0f, 0f); g.draw(part(PinPart.BED), o); g.draw(part(PinPart.FRAME), o); pieces(g, false); lights(g) }

    private fun pieces(g: ToyGfx, shadow: Boolean) {
        val o = at(0f, 0f, 0f); g.draw(part(PinPart.FITTINGS), o); g.draw(part(PinPart.DECOR), o)
        for (f in w.flippers) g.draw(part(PinPart.FLIPPER), at(f.x, 0f, -f.y, f.a * DEG))
        for (s in slings) { val k = sling[s.id]; val out = if (s.id == 0) 1f else -1f; val yaw = kotlin.math.atan2(s.y2 - s.y1, s.x2 - s.x1); val len = kotlin.math.hypot(s.x2 - s.x1, s.y2 - s.y1)
            at(s.cx + out * 0.16f * k, 0.30f, -s.cy, yaw * DEG); Matrix.scaleM(a, 0, len, 1f, 1f); g.draw(part(PinPart.SLING), a) }
        if (theme == PinTheme.WORKSHOP) g.draw(part(PinPart.INLAY), at(table.center, 0f, -6.6f))
        for ((i, s) in bumpers.withIndex()) {
            val size = s.r / 0.70f; g.draw(part(PinPart.BUMPER_BASE), at(s.x1, 0f, -s.y1, 0f, size))
            val k = bump[i]; at(s.x1, 0f, -s.y1, if (theme == PinTheme.WORKSHOP) turn[i] else 40f * i + 4f * sin(t * 1.1f + i)); Matrix.scaleM(a, 0, size * (1f + 0.9f * k), size * (1f - 1.1f * k).coerceIn(0.5f, 1.5f), size * (1f + 0.9f * k))
            if (!shadow) g.tint(tints[i % tints.size]).glow((abs(k) * 2.2f).coerceAtMost(0.35f), 0.4f); g.draw(part(PinPart.BUMPER), a)
        }
        val s = table.bowl; g.draw(part(PinPart.BOWL), at(s.x1, 0f, -s.y1 - 0.95f))
        // le couvercle s'ouvre vers le fond, autour de sa charnière ; la cloche de la serre, elle, se replie dans son socle
        val up = lid.coerceIn(-0.05f, 1.15f); at(s.x1, 0.26f, -s.y1 - 0.95f)
        if (theme == PinTheme.GREENHOUSE) Matrix.scaleM(a, 0, 1f, 1f - 0.84f * up.coerceAtMost(1f), 1f) else Matrix.rotateM(a, 0, (if (theme == PinTheme.WORKSHOP) -84f else -78f) * up, 1f, 0f, 0f)
        System.arraycopy(a, 0, c, 0, 16); if (!shadow) g.glow(0.10f * glow); g.draw(part(PinPart.LID), a)
        if (theme == PinTheme.WORKSHOP) for (k in 0..1) { System.arraycopy(c, 0, a, 0, 16); Matrix.translateM(a, 0, 0f, 0.175f + 0.03f * k, 0.95f); Matrix.rotateM(a, 0, if (k == 0) -hands / 12f - 60f else -hands, 0f, 1f, 0f); val q = if (k == 0) 0.72f else 1.05f; Matrix.scaleM(a, 0, 1.2f, 1f, q); g.draw(part(PinPart.HAND), a) }
        for (q in table.targets) { val k = star[q.id]; at(q.x1 + (if (q.x1 < 0f) -0.02f else 0.02f), 0f, -q.cy, if (q.x1 < 0f) 0f else 180f, 1f + 0.10f * k + 0.03f * k * sin(t * 5f + q.id)); if (!shadow) g.glow(0.42f * k, 0.6f); g.draw(part(PinPart.TARGET), a) }
        for (q in table.lanes) { val k = lane[q.id]; at(q.x, 0f, -q.y, 0f, 1f + 0.12f * k); if (!shadow) g.glow(0.75f * k, 0.7f); g.draw(part(PinPart.LANE), a) }
        when (theme) { PinTheme.LAGOON -> sleeper(g, shadow); PinTheme.GREENHOUSE -> flower(g, shadow); PinTheme.WORKSHOP -> clock(g) }
        for (x in GLOW_AT) { if (theme == PinTheme.LAGOON) at(x[0], 0.88f + 0.04f * sin(t * 1.3f + x[1]), -x[1], t * 6f, 0.80f + 0.024f * sin(t * 1.7f + x[0])) else at(x[0], 0.97f, -x[1], x[1] * 50f); if (!shadow) g.glow(0.16f + 0.4f * glow, 0.4f); g.draw(part(PinPart.GLOWER), a) }
        g.draw(part(PinPart.PLUNGER), at(PinTable.LANE_X, 0f, -PinTable.LANE_Y + PinWorld.R + 0.02f + 0.75f * w.pull - 0.15f * kick))
        for (q in w.balls) if (!q.gone && q.held <= 0f) ball(g, q)
    }

    private fun ball(g: ToyGfx, q: PinBall) {
        // le quaternion du plan (z vers l'œil) passe dans le repère du dessin (y vers le haut)
        val w = q.q[0]; val x = q.q[1]; val y = q.q[3]; val z = -q.q[2]
        java.util.Arrays.fill(b, 0f)
        b[0] = 1 - 2 * (y * y + z * z); b[1] = 2 * (x * y + w * z); b[2] = 2 * (x * z - w * y); b[4] = 2 * (x * y - w * z); b[5] = 1 - 2 * (x * x + z * z); b[6] = 2 * (y * z + w * x); b[8] = 2 * (x * z + w * y); b[9] = 2 * (y * z - w * x); b[10] = 1 - 2 * (x * x + y * y); b[15] = 1f
        Matrix.setIdentityM(c, 0); Matrix.translateM(c, 0, q.x, PinWorld.R, -q.y); Matrix.scaleM(c, 0, PinWorld.R, PinWorld.R, PinWorld.R); Matrix.multiplyMM(a, 0, c, 0, b, 0)
        g.draw(part(if (q.pearl) PinPart.PEARL else PinPart.BALL), a)
    }

    /** Elle dort, respire ; un passage la fait frémir ; au troisième, elle ouvre l'œil, bat de la queue et souffle. */
    private fun sleeper(g: ToyGfx, shadow: Boolean) {
        val s = table.sleeper[0]; val x = s.cx + 0.25f; val z = -s.cy; val breath = 0.018f * sin(t * 1.25f); val hop = wake * 0.16f * abs(sin(t * 4.2f))
        val stir = shake * 0.05f * sin(t * 30f)
        at(x, hop, z, stir * DEG + wake * 4f * sin(t * 4.2f)); Matrix.scaleM(a, 0, 1f + breath * 0.5f, 1f + breath + 0.05f * wake, 1f + breath * 0.5f); System.arraycopy(a, 0, c, 0, 16); g.draw(part(PinPart.SLEEPER), a)
        Matrix.translateM(a, 0, 1.95f, 0.66f, -0.22f); Matrix.rotateM(a, 0, 8f * sin(t * 1.25f) * (1f - wake) + wake * 26f * sin(t * 8.4f), 0f, 0f, 1f); g.draw(part(PinPart.TAIL), a)
        if (shadow) return
        System.arraycopy(c, 0, a, 0, 16); Matrix.translateM(a, 0, -1.12f, 0.80f, 0.76f); Matrix.scaleM(a, 0, 0.15f, 0.15f, 0.15f)
        g.eye[0] = 0.12f; g.eye[1] = 0.42f; g.eye[2] = 0.9f; g.eye[3] = 0.72f; g.lid[0] = 0.33f; g.lid[1] = 0.36f; g.lid[2] = 0.50f; g.lid[3] = -0.45f + 1.6f * max(wake, min(0.5f, shake)); g.draw(part(PinPart.EYE), a)
        if (spout > 0f) { val fx = g.fx; repeat(2) { fx.emit(3, x - 0.7f, 1.45f + hop, z, fx.rnd(-0.7f, 0.7f), fx.rnd(4f, 6.5f), fx.rnd(-0.7f, 0.7f), fx.rnd(0.6f, 1f), fx.rnd(0.12f, 0.24f), 0.78f, 0.95f, 1f, 0f, 9f, 0.4f) } }
    }

    /** La fleur de lune : un gros bouton fermé qui respire ; au troisième passage, ses onze pétales s'ouvrent grand. */
    private fun flower(g: ToyGfx, shadow: Boolean) {
        val s = table.sleeper[0]; val x = s.cx; val z = -s.cy; val sway = 1.2f * sin(t * 0.9f) + shake * 5f * sin(t * 26f); val open = wake * wake * (3f - 2f * wake)
        g.draw(part(PinPart.SLEEPER), at(x, 0f, z, sway))
        for (i in 0 until 11) { val inner = i >= 6; val yaw = if (inner) 36f + (i - 6) * 72f else i * 60f
            at(x, if (inner) 0.44f else 0.38f, z, yaw + sway); Matrix.translateM(a, 0, 0f, 0f, if (inner) 0.13f else 0.21f)
            Matrix.rotateM(a, 0, (if (inner) -5f + 41f * open else -11f + 78f * open) + 1.6f * sin(t * 1.3f + i), 1f, 0f, 0f); val q = if (inner) 0.88f else 1.04f; Matrix.scaleM(a, 0, q, q, q)
            if (!shadow) g.glow(0.16f * open + 0.05f * shake, 0.3f); g.draw(part(PinPart.TAIL), a) }
        if (!shadow) g.glow(0.55f * open, 0.7f); g.draw(part(PinPart.EYE), at(x, 0.56f, z, 0f, 0.13f + 0.13f * open))
    }

    /** La pendule : ses aiguilles tournent ; au troisième passage, la petite porte s'ouvre et l'oiseau de bois sort saluer. */
    private fun clock(g: ToyGfx) {
        val s = table.sleeper[0]; val yaw = kotlin.math.atan2(s.y2 - s.y1, s.x2 - s.x1) * DEG * 0.6f; val hop = shake * 0.4f * sin(t * 40f)
        at(s.cx, 0f, -s.cy, yaw + hop); System.arraycopy(a, 0, c, 0, 16); g.draw(part(PinPart.SLEEPER), a)
        for (k in 0..1) { System.arraycopy(c, 0, a, 0, 16); Matrix.translateM(a, 0, 0f, 1.08f, 0.655f + 0.02f * k); Matrix.rotateM(a, 0, if (k == 0) -hands / 12f + 50f else -hands, 0f, 0f, 1f); Matrix.rotateM(a, 0, 90f, 1f, 0f, 0f); val q = if (k == 0) 0.40f else 0.60f; Matrix.scaleM(a, 0, 0.8f, 0.6f, q); g.draw(part(PinPart.HAND), a) }
        val open = wake * wake * (3f - 2f * wake)
        System.arraycopy(c, 0, a, 0, 16); Matrix.translateM(a, 0, -0.23f, 0.40f, 0.63f); Matrix.rotateM(a, 0, -150f * open, 0f, 1f, 0f); g.draw(part(PinPart.TAIL), a)
        if (wake > 0.04f) { System.arraycopy(c, 0, a, 0, 16); Matrix.translateM(a, 0, 0f, 0.20f + 0.05f * open * abs(sin(t * 7f)), 0.28f + 0.42f * open); Matrix.rotateM(a, 0, 16f * sin(t * 3.1f) * open, 0f, 1f, 0f); g.draw(part(PinPart.EYE), a) }
    }

    /** Les lueurs : méduses, coupe ouverte, bulles de secours prêtes au bas des couloirs perdus. */
    private fun lights(g: ToyGfx) {
        when (theme) {
            PinTheme.LAGOON -> for (x in GLOW_AT) g.sprite(x[0], 1.75f, -x[1], 1.5f, 0, 1f, 0.66f, 0.68f, 0.16f + 0.25f * glow)
            else -> for (x in GLOW_AT) g.sprite(x[0], 1.55f, -x[1], 1.4f, 0, 1f, 0.74f, 0.42f, 0.18f + 0.20f * glow)
        }
        if (theme == PinTheme.GREENHOUSE) fireflies(g)
        val s = table.bowl; if (lid > 0.05f) g.sprite(s.x1, 0.5f, -s.y1, 1.9f + 0.1f * sin(t * 4f), 0, 1f, 0.90f, 0.82f, 0.42f * lid.coerceAtMost(1f))
        for ((k, o) in table.outs.withIndex()) if (w.rescues[k] > 0) { g.sprite(o.x, 0.32f + 0.05f * sin(t * 2f + k), -o.y + 1.1f, 0.34f, 2, 0.75f, 1f, 0.96f, 0.75f, 0.4f); g.sprite(o.x - 0.10f, 0.45f, -o.y + 1.0f, 0.10f, 0, 1f, 1f, 1f, 0.8f) }
        if (theme != PinTheme.LAGOON) for (q in table.targets) { val k = star[q.id]; if (k > 0.03f) g.sprite(q.x1 + (if (q.x1 < 0f) 0.25f else -0.25f), 0.55f, -q.cy, 0.85f, 0, 1f, 0.76f, 0.40f, 0.42f * k) }
        if (party > 0f && theme != PinTheme.LAGOON) g.sprite(table.sleeper[0].cx, 1.2f, -table.sleeper[0].cy, 3.8f, 0, 1f, 0.84f, 0.52f, 0.26f * min(1f, party)) else if (party > 0f) g.sprite(table.sleeper[0].cx, 1.2f, -table.sleeper[0].cy, 4.2f, 0, 0.7f, 0.95f, 1f, 0.30f * min(1f, party))
    }

    /** Douze lucioles tournent dans la cloche ; elle s'ouvre, et elles s'égaillent au-dessus de la table. */
    private fun fireflies(g: ToyGfx) {
        val s = table.bowl; val free = max(lid.coerceIn(0f, 1f), min(1f, party / 2f))
        for (i in 0 until 12) {
            val u = t * (0.7f + 0.09f * (i % 5)) + i * 2.1f; val far = 0.24f + 0.34f * (0.5f + 0.5f * sin(i * 3.7f)) + free * (0.5f + 0.24f * i); val lit = 0.55f + 0.45f * sin(t * (1.6f + 0.2f * (i % 4)) + i * 1.9f)
            val y = 0.52f + 0.28f * sin(u * 1.3f + i) + 0.10f * (i % 3) + free * (0.55f + 0.05f * i)
            val x = (s.x1 + far * cos(u)).coerceIn(-4.8f, 4.8f); val z = -s.y1 + far * sin(u * (if (free > 0.02f) 0.9f else 1f))
            g.sprite(x, y, z, 0.16f + 0.05f * lit, 0, 1f, 0.90f, 0.48f, 0.35f + 0.65f * lit)
        }
        g.sprite(s.x1, 0.62f, -s.y1, 1.35f, 0, 1f, 0.80f, 0.36f, 0.20f * (1f - free) + 0.20f * glow)
    }

    private companion object {
        const val DEG = 180f / PI.toFloat()
        /** Méduses, champignons ou petites lampes, posés sur le bord, hors du chemin de la bille. */
        val GLOW_AT = arrayOf(floatArrayOf(-5.45f, 13.2f), floatArrayOf(5.45f, 12.2f))
    }
}
