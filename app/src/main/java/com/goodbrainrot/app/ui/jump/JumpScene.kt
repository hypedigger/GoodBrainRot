package com.goodbrainrot.app.ui.jump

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
 * Saut vers les étoiles — la mise en scène 3D. Fait avancer les règles sur le fil OpenGL et les raconte à l'interface par
 * [heard] ; aucun verrou entre les deux.
 */
internal class JumpScene(first: JumpWorld) : ToyScene {
    @Volatile private var pending: JumpWorld? = first
    @Volatile private var go = false
    /** Où l'enfant montre, de -1 (gauche) à 1 (droite) de l'écran ; NaN : nulle part. */
    @Volatile var finger = Float.NaN
    @Volatile var held = false
    private var shown = Float.NaN
    val heard = ConcurrentLinkedQueue<JumpEvent>()
    /** Ce que le son suit d'une image à l'autre. */
    val air = JumpAir()
    // ce que l'affichage lit
    @Volatile var best = 0; private set
    @Volatile var starCount = 0; private set
    @Volatile var fuel = 0; private set
    @Volatile var saves = 0; private set

    /** Nouvelle ascension ; [now] : part tout de suite, sans l'accueil. */
    fun load(w: JumpWorld, now: Boolean) { finger = Float.NaN; go = false; pending = w; go = now }     // (le monde, puis le départ : jamais un départ donné à l'ancien monde)
    fun play() { go = true }

    private var w = first
    private lateinit var m: List<ToyMesh>
    private val rig = JumpArt.rig(); private val mouthZ by lazy { JumpArt.mouthZ() }
    private val root = FloatArray(16); private val a = FloatArray(16); private val b = FloatArray(16)

    // caméra et ressorts
    private var camY = 0f; private var camX = 0f; private var play = 0f; private var worldX = Float.NaN
    private val spring = FloatArray(10).also { it[0] = 1f }; private val speed = FloatArray(10)
    private var blink = 2f; private var gazeX = 0f; private var gazeY = 0f; private var cheer = 0f; private var oops = 0f; private var yaw = 0f
    private var fresh = true; private var wind = 0f; private var ballX = 9f; private var ballY = 0f; private var ballOut = 9f; private var frogZ = 0.12f

    override fun build() = JumpArt.jobs()
    override fun ready(m: List<ToyMesh>) { this.m = m }

    /** Ressort amorti : rebondit un peu autour de [to]. */
    private fun toward(i: Int, to: Float, k: Float, d: Float, dt: Float): Float { val s = dt.coerceAtMost(0.02f); repeat(if (dt > 0.02f) 2 else 1) { speed[i] += ((to - spring[i]) * k - speed[i] * d) * s; spring[i] += speed[i] * s }; return spring[i] }
    private fun ease(x: Float, to: Float, r: Float, dt: Float) = x + (to - x) * (1f - exp(-r * dt))

    override fun update(dt: Float, aspect: Float, g: ToyGfx) {
        pending?.let { w = it; pending = null; fresh = true; cheer = 0f; oops = 0f; ballOut = 9f }
        if (go && pending == null) { go = false; w.start(); finger = Float.NaN }
        val f = finger
        val t = tan(FOV * PI.toFloat() / 360f)
        // doigt levé : plus rien n'est montré (un toucher très court compte quand même une fois)
        val point = held || (f != shown && !f.isNaN()); shown = f
        worldX = if (!point || f.isNaN() || w.phase == JumpPhase.READY) Float.NaN else camX + f * t * aspect * dist(aspect, 1f)
        w.step(dt, worldX)
        best = w.best; fuel = w.fuel; starCount = w.starCount; saves = w.saves          // (avant de raconter : l'écran lit ces nombres en entendant l'événement)
        while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); show(e, g); heard.add(e) }
        air.vy = w.vy; air.height = w.y / w.rules.gap; air.under = w.homeCloud.y - w.y; air.phase = w.phase
        wind += dt; cheer = max(0f, cheer - dt); oops = max(0f, oops - dt)

        // la caméra suit l'ascension, jamais les rebonds
        val ready = w.phase == JumpPhase.READY
        play = if (fresh) (if (ready) 0f else 1f) else ease(play, if (ready) 0f else 1f, 2.6f, dt)
        val aimY = when (w.phase) { JumpPhase.OVER -> w.y + 1.2f; JumpPhase.ZOOM -> w.y + 1.6f; else -> max(w.homeCloud.y, min(w.y, w.homeCloud.y + w.rules.gap)) + LEAD }
        camY = if (fresh) aimY else ease(camY, aimY, if (w.phase == JumpPhase.ZOOM) 7f else if (w.phase == JumpPhase.PLAY && w.y > camY + 1f) 6f else 2.8f, dt)
        camX = if (fresh) 0f else ease(camX, w.x * 0.22f, 3f, dt)
        fresh = false
        val p = play * play * (3f - 2f * play); val d = dist(aspect, p)
        val c = g.cam; c.fov = FOV
        val focus = 0.55f + (camY - 0.55f) * p; val sway = sin(wind * 0.35f)
        val aside = if (aspect > 1f) -0.75f * (1f - p) else 0f        // couché, elle laisse la place au titre
        c.at[0] = camX + aside; c.at[1] = focus + (if (aspect < 1f) -0.08f else 0f) * (1f - p); c.at[2] = 0f
        c.eye[0] = aside + camX + sway * 0.5f + camX * 0.4f; c.eye[1] = c.at[1] + 0.9f - 0.2f * p + sin(wind * 0.27f) * 0.2f; c.eye[2] = d
        c.solve(aspect)
        light(g, camY / w.rules.gap)
        for (c in w.clouds) {
            val inTheWay = c.y > w.y + 0.06f && c.y - 1.0f < w.y + 2.2f && abs(c.x - w.x) < c.half + 1.0f && !ready && w.phase != JumpPhase.OVER
            c.back = ease(c.back, if (inTheWay || ready && c.step > 0) 1f else 0f, if (inTheWay) 20f else 13f, dt)
        }
        // les nuages à venir se gonflent juste sous les compteurs, jamais derrière
        ceiling = c.at[1] + d * c.tanV * (if (aspect < 1f) 0.36f + 0.24f * p else 0.94f)
        pose(dt, g); if (w.phase == JumpPhase.ZOOM) flames(dt, g)
    }
    /** Le feu du sac à dos, et la traîne arc-en-ciel qu'il laisse. */
    private fun flames(dt: Float, g: ToyGfx) {
        burn += dt * 95f; val fx = g.fx
        while (burn > 1f) { burn -= 1f; val back = fx.rnd() * dt; val y = w.y + 0.35f - w.vy * back; val x = w.x - w.vx * back
            if (fx.rnd() < 0.55f) fx.emit(0, x + fx.rnd(-0.22f, 0.22f), y, -0.25f, fx.rnd(-0.5f, 0.5f), w.vy * 0.2f - 3f, 0f, 0.38f, fx.rnd(0.3f, 0.5f), 1f, fx.rnd(0.45f, 0.85f), 0.2f, 1f, 0f, -0.3f)
            else { val c = INKS[fx.rnd(0f, INKS.size - 0.01f).toInt()]; fx.emit(3, x + fx.rnd(-0.35f, 0.35f), y - 0.3f, -0.35f, fx.rnd(-0.3f, 0.3f), 0f, 0f, 1.1f, fx.rnd(0.22f, 0.36f), ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f, 0f, 0f, -0.08f) } }
    }
    private var burn = 0f
    private var ceiling = 99f

    private fun dist(aspect: Float, p: Float): Float {
        val t = tan(FOV * PI.toFloat() / 360f)
        val near = max(4.6f / (2f * t * aspect), 4.6f / (2f * t)); val wide = max(6.9f / (2f * t * aspect), 8.4f / (2f * t))
        return near + (wide - near) * p
    }

    /** Du crépuscule rose à la nuit étoilée, puis des voiles colorés de l'espace. */
    private fun light(g: ToyGfx, h: Float) {
        val l = g.light; var i = 0; while (i < SKY.size - 2 && h > SKY[i + 1][0]) i++
        val k = ((h - SKY[i][0]) / (SKY[i + 1][0] - SKY[i][0])).coerceIn(0f, 1f); fun v(n: Int) = SKY[i][n] + (SKY[i + 1][n] - SKY[i][n]) * k
        for (n in 0..2) { l.top[n] = v(1 + n); l.mid[n] = v(4 + n); l.low[n] = v(7 + n); l.veil[n] = v(10 + n) }
        l.veil[3] = min(0.55f, h / 30f); l.horizon = -0.16f
        l.halo[0] = -0.5f; l.halo[1] = 0.05f; l.halo[2] = -1f; l.halo[3] = 9f; l.haloCol[0] = 1f; l.haloCol[1] = 0.55f; l.haloCol[2] = 0.65f; l.haloCol[3] = 0.30f * max(0.25f, 1f - h / 22f)
        set(l.key, -0.42f, 0.78f, 0.72f); set(l.keyCol, 2.05f, 1.95f, 1.95f); set(l.rim, 0.75f, 0.25f, -0.6f); set(l.rimCol, 1.5f, 0.75f, 1.0f)
        set(l.sky, 0.50f, 0.55f, 0.95f); set(l.gnd, 0.62f, 0.40f, 0.62f); l.expo = 0.82f; l.shadowDark = 0.30f
        l.fog[0] = 0f; l.fog[3] = 0f
        l.focus[0] = w.x * 0.5f; l.focus[1] = w.y; l.focus[2] = 0f; l.reach = 4.6f
        l.glow1 = 0.55f; l.glow2 = 0.75f; l.vignette = 0.42f
    }
    private fun set(v: FloatArray, x: Float, y: Float, z: Float) { v[0] = x; v[1] = y; v[2] = z }

    private fun show(e: JumpEvent, g: ToyGfx) {
        val fx = g.fx
        when (e) {
            is JumpEvent.Land -> { val c = e.cloud
                repeat(if (e.fresh) 9 else 5) { val s = fx.rnd(-1f, 1f); fx.emit(3, w.x + s * 0.4f, c.y + 0.02f, 0.45f, s * 2.4f, fx.rnd(0.2f, 1.2f), fx.rnd(0f, 0.8f), 0.55f, 0.20f, 1f, 0.97f, 1f, 0f, 0f, 0.7f) }
                if (e.fresh) { fx.burst(7, c.x, c.y + 0.1f, 0.9f, 2.6f, 0.19f, 1f, 0.92f, 0.6f); cheer = max(cheer, 0.45f) }
            }
            is JumpEvent.Star -> { fx.burst(12, e.x, e.y, 0.2f, 3.4f, 0.21f, 1f, 0.84f, 0.35f); fx.emit(2, e.x, e.y, 0.2f, 0f, 0f, 0f, 0.4f, 0.4f, 1f, 0.9f, 0.6f, 1f, 0f, 3f); cheer = max(cheer, 0.5f) }
            JumpEvent.Blast -> { cheer = JumpWorld.ZOOM + 0.6f; fx.burst(40, w.x, w.y + 0.4f, 0.3f, 7f, 0.26f, 1f, 0.75f, 0.35f); fx.emit(2, w.x, w.y + 0.5f, 0.3f, 0f, 0f, 0f, 0.6f, 0.7f, 1f, 0.85f, 0.5f, 1f, 0f, 7f) }
            is JumpEvent.Zoom -> { val c = INKS[e.step % INKS.size]; fx.burst(18, (if (e.step % 2 == 0) 1f else -1f) * fx.rnd(1.2f, 2.4f), w.y + fx.rnd(1.5f, 3.5f), -0.6f, 4.6f, 0.24f, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f) }
            is JumpEvent.Spring -> { fx.emit(2, e.cloud.x, e.cloud.y + 0.2f, 0.3f, 0f, 0f, 0f, 0.5f, 0.5f, 1f, 0.6f, 0.85f, 1f, 0f, 4f); fx.burst(16, e.cloud.x, e.cloud.y + 0.2f, 0.3f, 4.5f, 0.2f, 1f, 0.6f, 0.85f); cheer = 1.4f }
            is JumpEvent.Station -> { fx.confetti(60, e.cloud.x, e.cloud.y + 1f, 0.6f, 8.5f, 0.13f); cheer = 1.6f }
            is JumpEvent.Caught -> { oops = 0.6f; ballX = w.x + 3.5f; ballY = w.y - 2f; ballOut = 0f }
            is JumpEvent.Over -> { if (e.moon) { fx.confetti(110, w.x, w.y + 1.4f, 0.8f, 10f, 0.14f); cheer = 99f } }
        }
    }

    // ------------------------------------------------------------------ la grenouille
    private fun pose(dt: Float, g: ToyGfx) {
        val t = wind; val r = rig; r.reset()
        val ready = w.phase == JumpPhase.READY; val ride = w.phase == JumpPhase.RIDE; val chute = w.phase == JumpPhase.OVER && cheer < 50f
        val u = (w.vy / 8.5f).coerceIn(-1.2f, 1.2f); val rocket = w.phase == JumpPhase.ZOOM; val air = if (ready || ride) 0f else 1f
        val up = max(0f, u); val down = max(0f, -u); val top = max(0f, 1f - abs(u) * 1.7f) * air
        // tassement au rebond, étirement en montée : un ressort, pas une courbe
        val press = if (air > 0f && w.since < 0.09f) 1f - w.since / 0.09f else 0f
        val sq = toward(0, 1f + 0.16f * up * air - 0.40f * press + 0.05f * down * air - (if (ready) 0.012f * sin(t * 2.2f) else 0f), 420f, 17f, dt)
        val wantYaw = when { ready -> 0.10f * sin(t * 0.7f); ride -> 0f; else -> (w.vx * 0.17f).coerceIn(-0.85f, 0.85f) }
        yaw = ease(yaw, wantYaw, 9f, dt)
        val lean = toward(1, if (ready || ride) 0f else (-w.vx * 0.055f).coerceIn(-0.35f, 0.35f), 120f, 13f, dt)
        // bras : loin derrière le mouvement, avec un petit rebond
        val armUp = toward(2, when { ready -> 0.05f; rocket -> 2.35f; ride || chute -> 1.75f; cheer > 0.1f -> 1.9f; else -> -0.35f * up + 1.25f * down + 0.75f * top }, 150f, 11f, dt)
        val flap = if (cheer > 0.1f) 0.22f * sin(t * 22f) else 0f
        for (s in 0..1) {
            val k = if (s == 0) 1f else -1f
            if (ready && s == 0) { r.rot(JumpArt.arm(s), 0f, 0f, 1.15f + 0.05f * sin(t * 6.4f)); r.rot(JumpArt.hand(s), -0.15f, 0f, 0.95f + 0.42f * sin(t * 6.4f)) }
            else if (ready) { r.rot(JumpArt.arm(s), -0.30f, 0f, k * -0.28f); r.rot(JumpArt.hand(s), -0.35f, 0f, k * -0.45f) }
            else { r.rot(JumpArt.arm(s), -0.10f * up, 0f, k * (armUp + flap)); r.rot(JumpArt.hand(s), 0f, 0f, k * (0.30f * armUp + 0.12f - 0.4f * up)) }
            val tuck = toward(3 + s, when { ready -> 1.18f; rocket -> 0.05f + 0.08f * sin(t * 24f + s * 3f); ride || chute -> 0.55f + 0.15f * sin(t * 5f + s * 3f); else -> 0.95f * top + 0.40f * down + 1.0f * press - 0.12f * up }, 210f, 15f, dt)
            r.rot(JumpArt.thigh(s), -tuck, k * 0.12f * tuck, k * 0.24f * tuck)
            r.rot(JumpArt.shin(s), (if (ready) 0.72f else 1.45f) * tuck * 0.8f + 0.2f * up, 0f, 0f)
            r.rot(JumpArt.foot(s), if (ready) 0.35f else 0.85f * up * air - 0.35f * tuck - 0.3f * down * air, 0f, 0f)
        }
        // tête : regarde où l'on va, en retard sur le corps
        val n = w.next; val tx = if (n == null || ready) 0f else ((n.x - w.x) * 0.28f).coerceIn(-1f, 1f); val ty = if (ready) 0f else if (u > -0.2f) 0.7f else -0.35f
        gazeX = ease(gazeX, tx, 8f, dt); gazeY = ease(gazeY, ty, 8f, dt)
        val nod = toward(5, -0.16f * gazeY + 0.24f * press + 0.05f * sin(t * 1.9f) * (1f - air), 130f, 10f, dt)
        r.rot(JumpArt.HEAD, nod, gazeX * 0.35f + (if (ready) 0.14f * sin(t * 0.9f + 1f) else 0f), -lean * 0.7f + (if (ready) 0.07f * sin(t * 1.3f) else 0f)); r.scale(JumpArt.HEAD, 1f + (1f - sq) * 0.10f, 1f + (sq - 1f) * 0.10f, 1f)
        r.solve()
        blink -= dt; if (blink < -0.16f) blink = g.fx.rnd(1.6f, 4.2f)

        // sur la lune, elle se pose au sommet de la boule, un peu plus loin
        val onMoon = w.homeCloud.kind == CloudKind.MOON && w.y > w.homeCloud.y - 0.3f
        frogZ = ease(frogZ, if (onMoon) MOON_Z else 0.12f, 9f, dt)
        val hang = if (ready) -0.30f else if (ride || chute) 0.02f else 0f
        Matrix.setIdentityM(root, 0); Matrix.translateM(root, 0, w.x, w.y + hang, frogZ)
        Matrix.rotateM(root, 0, lean * 57.3f, 0f, 0f, 1f); Matrix.rotateM(root, 0, yaw * 57.3f + (if (rocket) { val q = ((w.zoomT - 0.45f) / 1.1f).coerceIn(0f, 1f); 720f * q * q * (3f - 2f * q) } else 0f), 0f, 1f, 0f)
        val wide = 1f / kotlin.math.sqrt(sq.coerceIn(0.5f, 1.5f)); Matrix.scaleM(root, 0, wide, sq.coerceIn(0.5f, 1.5f), wide)
    }

    private fun frog(g: ToyGfx, shadow: Boolean) {
        g.draw(m[Mesh.FROG], root, rig)
        if (shadow) return
        rig.attach(a, root, JumpArt.HEAD)
        val lidDown = if (blink < 0f) 1f - abs(blink + 0.08f) / 0.08f else 0f
        for (s in intArrayOf(1, -1)) {
            Matrix.translateM(b, 0, a, 0, s * JumpArt.EYE[0], JumpArt.EYE[1], JumpArt.EYE[2]); Matrix.scaleM(b, 0, JumpArt.EYE_R, JumpArt.EYE_R, JumpArt.EYE_R)
            g.eye[0] = s * 0.10f + gazeX * 0.45f; g.eye[1] = 0.02f + gazeY * 0.38f; g.eye[2] = 0.95f; g.eye[3] = if (oops > 0f) 0.42f else 0.60f
            g.lid[0] = 0.40f; g.lid[1] = 0.78f; g.lid[2] = 0.20f; g.lid[3] = 1.15f - 1.75f * lidDown
            g.draw(m[Mesh.GLOBE], b)
        }
        val licking = tongue(g)
        val open = when { licking -> 0.9f; oops > 0f -> 0.55f; cheer > 0.05f -> 1f; w.phase == JumpPhase.PLAY && w.vy < -4f -> 0.45f; else -> 0f }
        val o = toward(6, open, 260f, 20f, 1f / 60f)
        if (o > 0.08f) { Matrix.translateM(b, 0, a, 0, 0f, 1.235f - 0.02f * o, mouthZ - 0.035f); Matrix.scaleM(b, 0, 0.30f + 0.10f * o, 0.42f * o, 0.62f); g.draw(m[Mesh.MOUTH], b) }
        else g.draw(m[Mesh.SMILE], a)
    }

    private val tip = FloatArray(4); private val root4 = floatArrayOf(0f, 1.235f, 0f, 1f); private val from = FloatArray(4)
    /** Coup de langue : elle file jusqu'à l'étoile, colle, et la ramène à la bouche. [a] : repère de la tête. */
    private fun tongue(g: ToyGfx): Boolean {
        val s = w.licked ?: return false; val q = w.lick / JumpWorld.LICK; if (q >= 1f) return false
        root4[2] = mouthZ - 0.04f; Matrix.multiplyMV(from, 0, a, 0, root4, 0)
        val k = if (q < 0.35f) q / 0.35f else 1f - (q - 0.35f) / 0.65f
        tip[0] = from[0] + (s.x - from[0]) * k; tip[1] = from[1] + (s.y - from[1]) * k; tip[2] = from[2] + (0.25f - from[2]) * k
        val dx = tip[0] - from[0]; val dy = tip[1] - from[1]; val dz = tip[2] - from[2]; val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
        if (len > 0.05f) {
            // un ellipsoïde étiré de la bouche au bout : colonne x le long de la langue
            val ux = dx / len; val uy = dy / len; val r = 0.075f
            Matrix.setIdentityM(b, 0); Matrix.translateM(b, 0, (from[0] + tip[0]) / 2f, (from[1] + tip[1]) / 2f, (from[2] + tip[2]) / 2f + 0.03f); Matrix.rotateM(b, 0, kotlin.math.atan2(uy, ux) * 57.3f, 0f, 0f, 1f); Matrix.scaleM(b, 0, len * 0.54f, r, r)
            g.tint(0xFF6F8F); g.draw(m[Mesh.GLOBE], b)
        }
        Matrix.setIdentityM(b, 0); Matrix.translateM(b, 0, tip[0], tip[1], tip[2] + 0.04f); Matrix.scaleM(b, 0, 0.13f, 0.13f, 0.13f); g.tint(0xFF6F8F); g.draw(m[Mesh.GLOBE], b)
        if (q >= 0.35f) { val z = 0.34f * (0.35f + 0.65f * k); Matrix.setIdentityM(b, 0); Matrix.translateM(b, 0, tip[0], tip[1], tip[2] + 0.12f); Matrix.rotateM(b, 0, wind * 500f % 360f, 0f, 1f, 0f); Matrix.scaleM(b, 0, z, z, z); g.draw(m[Mesh.STAR], b) }
        return true
    }

    // ------------------------------------------------------------------ nuages
    private fun cloudAt(c: Cloud): Boolean {
        val gone = if (c.gone >= 0f) c.gone / 0.35f else 0f; if (gone >= 1f || c.kind == CloudKind.MOON) return false
        // tassement sous les pieds, puis retour en gelée ; les nouveaux venus arrivent en gonflant
        val j = if (c.hit in 0f..1.4f) sin(c.hit * 17f) * exp(-c.hit * 4.2f) else 0f
        val rise = ((ceiling - c.y) / 1.1f).coerceIn(0f, 1f); val grow = rise * rise * (3f - 2f * rise) * (if (c.step < 2) 1f else play)
        val s = c.half / 1.22f * (1f - gone) * grow; if (s < 0.03f) return false
        val bob = sin(wind * 1.1f + c.phase * 6.28f) * 0.05f
        Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, c.x, c.y + 0.03f + bob - 0.30f * j * (1f - gone), -1.9f * c.back)
        Matrix.scaleM(a, 0, s * (1f + 0.10f * j), min(s, 1.25f) * (1f - 0.22f * j), min(s, 1.3f) * (1f + 0.06f * j)); return true
    }
    private fun clouds(g: ToyGfx, shadow: Boolean) {
        for (c in w.clouds) {
            // l'ombre ne couvre que les abords de la grenouille ; la scène, que ce qui se voit
            if (if (shadow) abs(c.y - w.y) > SHADE else !g.seesY(c.y, 0f, 1.5f)) continue
            if (c.kind == CloudKind.MOON) { Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, c.x, c.y + 0.02f, MOON_Z - 1.6f * c.back); Matrix.scaleM(a, 0, 0.6f, 0.6f, 0.6f); g.draw(m[Mesh.MOON], a); continue }
            if (!cloudAt(c)) continue
            if (!shadow) when (c.kind) {
                CloudKind.MELTING -> g.tint(0xB9CDF7); CloudKind.SPRING -> g.tint(0xFFE0EF); CloudKind.MOVING -> g.tint(0xE6F4FF); CloudKind.WIDE -> g.tint(0xFFF3E6)
                else -> if (c.step % 3 == 1) g.tint(0xF3EEFF) else if (c.step % 3 == 2) g.tint(0xFFF1F6)
            }
            g.draw(m[(if (shadow) Mesh.FAR_CLOUD else Mesh.CLOUD) + c.step % 2], a)
            if (shadow && c.kind != CloudKind.SPRING) continue
            if (c.kind == CloudKind.SPRING) { val e = if (c.hit in 0f..1f) sin(c.hit * 24f) * exp(-c.hit * 5f) else 0.04f * sin(wind * 5f); Matrix.scaleM(b, 0, a, 0, 1f + 0.12f * e, 1f - 0.5f * e, 1f); g.draw(m[Mesh.JELLY], b) }
            if (shadow) continue
            if (c.kind == CloudKind.MOVING) for (s in intArrayOf(1, -1)) { Matrix.translateM(b, 0, a, 0, s * 1.42f, -0.35f, 0.1f); Matrix.rotateM(b, 0, s * 62f, 0f, 1f, 0f); Matrix.rotateM(b, 0, (wind * 620f) % 360f, 0f, 0f, 1f); g.draw(m[Mesh.PROP], b) }
            if (c.kind == CloudKind.WIDE && c.step > 0) { Matrix.translateM(b, 0, a, 0, 0.92f, 0f, -0.1f); Matrix.rotateM(b, 0, 8f * sin(wind * 2.6f), 0f, 1f, 0f); g.draw(m[Mesh.FLAG], b) }
        }
    }

    private fun balloonAt(): Boolean {
        val ride = w.phase == JumpPhase.RIDE; val chute = w.phase == JumpPhase.OVER && cheer < 50f
        if (ride || chute) { val k = if (ride) min(1f, w.rideT / 0.35f) else min(1f, w.overT / 0.8f); ballX = ballX + (w.x - ballX) * k; ballY = ballY + (w.y - ballY) * k; ballOut = 0f }
        else { ballOut += 1f / 60f; if (ballOut > 3f) return false; ballX += 0.05f; ballY += 0.055f }
        Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, ballX, ballY - 0.05f, 0.1f); Matrix.rotateM(a, 0, 4f * sin(wind * 2f), 0f, 0f, 1f); return true
    }

    override fun casters(g: ToyGfx) { clouds(g, true); frog(g, true) }

    override fun main(g: ToyGfx) {
        // la grenouille d'abord : ses ombres portées restent sur les nuages
        frog(g, false); clouds(g, false)
        if (balloonAt()) g.draw(m[Mesh.BALLOON], a)
        for (s in w.stars) {
            if (s.taken >= 0f && (s !== w.licked || w.lick > 0.35f * JumpWorld.LICK) || !g.seesY(s.y, 0f, 0.6f)) continue
            val p = (1f + 0.08f * sin(wind * 4f + s.y)) * ((ceiling - s.y) / 0.8f).coerceIn(0f, 1f); if (p < 0.05f) continue; Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, s.x, s.y + 0.08f * sin(wind * 2f + s.x), 0f); Matrix.rotateM(a, 0, 28f * sin(wind * 1.8f + s.y), 0f, 1f, 0f); Matrix.scaleM(a, 0, 0.34f * p, 0.34f * p, 0.34f * p)
            g.draw(m[Mesh.STAR], a); g.sprite(s.x, s.y, -0.2f, 0.95f, 0, 1f, 0.78f, 0.35f, 0.30f)
        }
        if (w.phase == JumpPhase.PLAY && !worldX.isNaN() && held) { val y = w.y - 0.1f; g.sprite(worldX, y, 0.4f, 0.55f, 2, 1f, 1f, 1f, 0.35f); g.sprite(worldX, y, 0.4f, 0.5f, 0, 1f, 1f, 1f, 0.35f) }
        // étoiles du ciel : nettes devant le lointain flou, elles défilent à peine
        val c = g.cam; val high = (camY / w.rules.gap / 8f).coerceIn(0.35f, 1f); val hz = 60f; val hh = (c.eye[2] + hz) * c.tanV * 1.08f; val hw = hh * c.aspect
        for (i in 0 until 130) {
            val u = frac(i * 0.754877f + 0.13f); val v = frac(i * 0.569840f - camY * 0.0085f * (0.6f + frac(i * 0.37f)))
            val tw = 0.55f + 0.45f * sin(wind * (0.8f + 2f * frac(i * 0.61f)) + i); val big = i % 13 == 0; val s = if (big) 0.95f else 0.16f + 0.20f * frac(i * 0.91f)
            val x = c.at[0] + (u * 2f - 1f) * hw * 1.05f; val y = c.at[1] + (v * 2f - 1f) * hh
            if (big) g.sprite(x, y, -hz, s * (0.8f + 0.3f * tw), 1, 1f, 0.93f, 0.72f, 0.9f * high) else g.sprite(x, y, -hz, s * 1.6f, 0, 0.85f, 0.9f, 1f, tw * high)
        }
        // poussières de lumière, tout près
        for (i in 0 until 14) { val v = frac(i * 0.381966f - camY * 0.03f + wind * 0.012f); g.sprite(sin(i * 2.4f) * 3.4f + 0.3f * sin(wind * 0.5f + i), camY + (v - 0.5f) * 12f, 1.6f + (i % 3) * 0.5f, 0.10f + 0.05f * (i % 4), 0, 1f, 0.8f, 0.9f, 0.22f + 0.14f * sin(wind + i)) }
    }

    override fun far(g: ToyGfx) {
        val par = camY * 0.45f         // tours : elles défilent plus lentement que les nuages
        val top = 26f; val c = g.cam
        for (s in intArrayOf(-1, 1)) {
            val off = if (s < 0) 0f else 1.6f; val z = -9f; val x = c.at[0] + s * min(7.2f, (c.eye[2] - z) * c.tanV * c.aspect * 0.97f)
            for (k in -4..(top / 3.4f).toInt()) { val y = k * 4f + off; val dy = y - (camY - par); if (y > top + off || !g.seesY(camY + dy, z, 2.6f)) continue
                Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, camY + dy, z); Matrix.rotateM(a, 0, -s * 16f, 0f, 1f, 0f); g.tint(0xE6CDEE); g.draw(m[Mesh.TOWER], a) }
            for (k in 0..2) { val y = off + (if (s < 0) 10.4f else 5.2f) + k * 11.5f - (if (k == 2) 1f else 0f); val dy = y - (camY - par); if (!g.seesY(camY + dy, z, 1.8f)) continue
                Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, camY + dy, z + 0.4f); Matrix.rotateM(a, 0, wind * 8f, 0f, 1f, 0f); g.draw(m[Mesh.LANTERN], a) }
        }
        // grands nuages roses : une mer au départ, puis quelques-uns qui flottent
        for (i in 0 until 22) {
            val sea = i < 14; val z = -5f - (i * 5 % 9); val x = (frac(i * 0.618f) * 2f - 1f) * (if (sea) 11f else 9f) + 0.4f * sin(wind * 0.2f + i)
            val y0 = if (sea) -5.6f + (i % 3) * 0.7f - z * -0.10f else 6f + (i - 14) * 7.5f; val dy = y0 - camY * 0.55f; val sc = (if (sea) 2.6f else 1.5f) + 0.8f * frac(i * 0.37f); if (!g.seesY(camY + dy, z, sc) || !g.seesX(x, z, sc * 1.6f)) continue
            Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, camY + dy, z); Matrix.scaleM(a, 0, sc, sc, sc); g.tint(PUFF[i % PUFF.size]); g.draw(m[Mesh.FAR_CLOUD], a)
        }
        // planètes, anneaux et montgolfières, à des hauteurs différentes
        for (i in 0 until 18) {
            val s = if (i % 2 == 0) -1f else 1f; val y0 = 1.5f + i * 4.6f; val dy = y0 - camY * (0.42f + 0.05f * (i % 3)); val x = s * (3.4f + 2.6f * frac(i * 0.43f)); val z = -7f - (i % 4) * 1.6f; if (!g.seesY(camY + dy, z, 1.6f) || !g.seesX(x, z, 1.6f)) continue
            val y = camY + dy + 0.25f * sin(wind * 0.6f + i)
            Matrix.setIdentityM(a, 0); Matrix.translateM(a, 0, x, y, z)
            when { i % 5 == 1 -> { val q = 0.42f; Matrix.scaleM(a, 0, q, q, q); g.draw(m[Mesh.BALLOON], a) }
                i % 5 == 3 -> { Matrix.rotateM(a, 0, 24f, 0f, 0f, 1f); Matrix.rotateM(a, 0, 18f, 1f, 0f, 0f); val q = 0.75f + 0.3f * frac(i * 0.7f); Matrix.scaleM(a, 0, q, q, q); g.tint(TONES[i % TONES.size]); g.draw(m[Mesh.SATURN], a) }
                else -> { val q = 0.42f + 0.7f * frac(i * 0.29f); Matrix.scaleM(a, 0, q, q, q); g.tint(TONES[i % TONES.size]); g.draw(m[Mesh.GLOBE], a) } }
        }
    }
    private fun frac(x: Float) = x - kotlin.math.floor(x)

    private companion object {
        const val FOV = 36f; const val LEAD = 1.5f; const val MOON_Z = -1.3f
        /** Au-dessus ou au-dessous de la grenouille, distance où un nuage peut encore ombrer ce qu'on voit près d'elle. */
        const val SHADE = 5.2f
        val INKS = intArrayOf(0xFF5C86, 0xFF8A2E, 0x18B08A, 0x2F8DF5, 0x8A5CF0)
        val PUFF = intArrayOf(0xF7B6D2, 0xC7B4F2, 0xF9C9D8, 0xB4B9F4); val TONES = intArrayOf(0xF2A65A, 0x5CC7E6, 0xF283A8, 0x9C86F0, 0x7ED9A8, 0xFFE08A)
        // hauteur, puis haut, milieu et bas du ciel, puis voiles de couleur
        val SKY = arrayOf(
            floatArrayOf(-2f, 0.13f, 0.14f, 0.38f, 0.42f, 0.30f, 0.62f, 0.86f, 0.52f, 0.68f, 0.30f, 0.12f, 0.30f),
            floatArrayOf(6f, 0.08f, 0.10f, 0.31f, 0.22f, 0.21f, 0.50f, 0.56f, 0.36f, 0.62f, 0.30f, 0.12f, 0.34f),
            floatArrayOf(16f, 0.05f, 0.06f, 0.23f, 0.11f, 0.13f, 0.38f, 0.26f, 0.20f, 0.48f, 0.34f, 0.12f, 0.40f),
            floatArrayOf(30f, 0.03f, 0.05f, 0.18f, 0.05f, 0.13f, 0.30f, 0.09f, 0.22f, 0.42f, 0.05f, 0.34f, 0.42f),
            floatArrayOf(48f, 0.07f, 0.03f, 0.18f, 0.17f, 0.07f, 0.32f, 0.33f, 0.12f, 0.42f, 0.46f, 0.12f, 0.32f),
            floatArrayOf(70f, 0.02f, 0.03f, 0.12f, 0.06f, 0.08f, 0.24f, 0.14f, 0.16f, 0.36f, 0.20f, 0.20f, 0.50f)
        )
    }
}
