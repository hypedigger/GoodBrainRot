package com.goodbrainrot.app.ui.dino

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.goodbrainrot.app.ui.Quality
import com.goodbrainrot.app.ui.toy.SkinMesh
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.ToyShaders
import com.goodbrainrot.app.ui.toy.rgb
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Le visage de [q] à cet instant, tel que le nuanceur l'attend (uFace : onze fois quatre nombres). */
internal fun faceLook(q: Plan, b: DinoBody, look: FloatArray) {
    val f = q.face; java.util.Arrays.fill(look, 0f); fun put(k: Int, v: FloatArray, n: Int = v.size, from: Int = 0) { for (s in 0 until n) look[k * 4 + s] = v[from + s] }
    put(0, f.eye); put(1, f.axis); look[7] = f.brow[4] + b.tiltNow; put(2, f.eyeR); look[10] = f.brow[5]; put(3, f.iris); put(4, f.cheek); put(5, f.nose); put(6, f.brow, 4); put(7, f.mouth); put(8, f.open); put(9, b.face, 4); put(10, b.face, 4, 4)
    if (q.coat != null) look[11] = 0.42f
}

/** Où l'on en est, vu de l'écran : on cherche le sol, on peut poser l'œuf (ou le carton), il est là, l'animal est là. */
internal enum class Stage { SEEK, AIM, EGG, ALIVE }

/**
 * La scène : le compagnon, son œuf ou son carton, son repas, son jouet, et autour soit l'image de la caméra, soit le salon dessiné. Une seule chose
 * change entre les deux : d'où vient la caméra ([ArPose] ou le doigt) et ce qu'il y a derrière.
 */
internal class DinoScene(@Volatile private var species: Species, private val knocks: Int) : ToyScene("dino") {
    override val skinned get() = true

    // ---- vu de l'écran
    @Volatile var stage = Stage.SEEK; private set
    @Volatile var mood = Mood.EGG; private set
    @Volatile var knocked = 0; private set
    @Volatile var leafOut = false; private set
    /** Vrai quand l'image de la caméra est vraiment à l'écran ; [lost] : elle n'a pas voulu, on est au salon. */
    @Volatile var real = false; private set
    @Volatile var lost = false; private set
    /** L'animal est hors de l'image : direction en degrés (0 = à droite, 90 = en bas) ; NaN s'il se voit. */
    @Volatile var away = Float.NaN; private set
    // ---- téléphone modeste (réglage Normal) : moins de couches de poils d'abord, l'image moins fine ensuite ; Mollo part déjà léger, HD ne cède rien
    override val brisk get() = true
    override val shadowSize = if (Quality.light) 1024 else 2048
    override fun lighten(): Boolean { if (stage != Stage.ALIVE || plan.coat == null || layers <= FEW) return false; layers = max(FEW, layers - 3); return true }
    override fun enrich(): Boolean { if (Quality.light || layers >= MANY) return false; layers = min(MANY, layers + 3); return true }
    /** Les compagnons déjà sculptés, prêts à poser. */
    @Volatile var able: Set<Species> = emptySet(); private set
    val cues = ConcurrentLinkedQueue<Cue>()
    private val todo = ConcurrentLinkedQueue<() -> Unit>()

    // ---- demandes de l'écran
    @Volatile private var pose: SensorPose? = null; @Volatile private var lens: DinoCamera? = null; private var tied = -1; private var oes = 0; private var oesGen = -1
    /** Passe à la caméra (ou au salon, avec null). */
    fun source(p: SensorPose?, c: DinoCamera?) { todo.add { pose = p; lens = c; tied = -1; lost = false; real = false; restart() } }
    fun choose(s: Species) { if (s != species || stage == Stage.ALIVE) { want(s, true); todo.add { species = s; restart() } } }
    fun again() { todo.add { restart() } }
    fun call() { todo.add { mind?.call() } }
    fun play() { todo.add { mind?.play() } }
    fun play(a: Act) { todo.add { mind?.play(a) } }
    /** Ce que les boutons cachent de l'image, en bas et à droite (fractions) : le salon se décale d'autant. */
    @Volatile var veilX = 0f; @Volatile var veilY = 0f
    fun leaf(on: Boolean) { todo.add { leafAt[0] = 0.5f; leafAt[1] = if (pose == null) 0.60f else 0.62f; mind?.offer(on) } }
    private fun restart() { stage = Stage.SEEK; mind = null; bits.forEach { it.life = 0f }; yawV = 0f }

    // ---- doigts (fractions de l'écran, y vers le bas)
    private var grab = 0          // 0 rien, 1 l'animal, 2 le décor, 3 la branche
    private var moved = 0f; private var tx = 0f; private var ty = 0f; private val leafAt = floatArrayOf(0.5f, 0.6f)
    fun down(x: Float, y: Float) { todo.add { tx = x; ty = y; moved = 0f; grab = if (mind?.leaf == true) 3 else if (stage == Stage.ALIVE && onSkin(x, y)) 1 else 2; palm = false } }
    fun move(x: Float, y: Float) { todo.add {
        val dx = x - tx; val dy = y - ty; tx = x; ty = y; val d = sqrt(dx * dx + dy * dy); moved += d
        when (grab) { 1 -> if (FRIENDS_NEW) stroke(x, y, dx, dy, d) else if (onSkin(x, y)) { mind?.pet(d * 1.1f, x - 0.5f); if (d > 0.004f) puff(x, y) }
            3 -> { leafAt[0] = x.coerceIn(0.1f, 0.9f); leafAt[1] = y.coerceIn(0.2f, 0.85f) }
            2 -> if (pose == null) { val w = min(1.6f, viewW.toFloat() / viewH); yawV = -dx * 2300f * w; yaw -= dx * 150f * w; pitch = (pitch + dy * 60f).coerceIn(5f, 52f) } }
    } }
    fun up(x: Float, y: Float) { todo.add { if (moved < 0.03f) tap(x, y); grab = 0; palm = false } }
    /** Une photo : il se tourne et sourit si on le voit ; la réponse arrive par [Cue.SMILE], ou tout de suite. */
    fun smile() { todo.add { if (away.isNaN() && mind?.pose() == true) near = 1f else cues.add(Cue.SMILE) } }
    private var near = 0f; private var nearS = 0f
    fun pinch(k: Float) { todo.add { if (pose == null) zoom = (zoom * k).coerceIn(0.72f, 1.6f); moved = 1f } }

    // ---- la main qui caresse : elle suit le doigt, couchée sur la peau
    private var palm = false; private var palmK = 0f; private var palmT = 0f; private val spotAt = FloatArray(9); private val palmAt = FloatArray(3); private val palmN = floatArrayOf(0f, 1f, 0f); private val palmD = floatArrayOf(0f, 0f, 1f); private val goalN = floatArrayOf(0f, 1f, 0f); private val goalD = floatArrayOf(0f, 0f, 1f)
    private fun stroke(x: Float, y: Float, dx: Float, dy: Float, d: Float) {
        val b = mind?.body ?: return; ray(vm, fov, viewW.toFloat() / viewH, x, y, r3); val bone = b.hit(e3, r3, spotAt); if (bone < 0) { palm = false; return }
        if (moved < 0.014f) return
        for (i in 0..2) goalN[i] = spotAt[3 + i]
        // les doigts vers le haut de l'écran, tournés un peu vers là où va la main
        val asp = viewW.toFloat() / viewH; val gx = dx * asp; val gy = -dy; val l = sqrt(gx * gx + gy * gy); val k = if (l > 0.002f) 0.55f / l else 0f
        for (i in 0..2) { val up = vm[1 + i * 4]; val rt = vm[i * 4]; val g = up + (rt * gx + up * max(0f, gy)) * k; goalD[i] += (g - goalD[i]) * min(1f, 0.10f + d * 6f) }
        if (!palm && palmK < 0.05f) { for (i in 0..2) { palmAt[i] = spotAt[i]; palmN[i] = goalN[i]; goalD[i] = vm[1 + i * 4]; palmD[i] = goalD[i] } }
        palm = true; palmT = 0f; mind?.stroke(b.zone(bone, spotAt[6], spotAt[7], spotAt[8]), spotAt[6], d * 1.1f, x - 0.5f)
        if (d > 0.004f && clock - puffAt > 0.45f) { puffAt = clock; burst(spotAt[0] + spotAt[3] * 0.1f, spotAt[1] + spotAt[4] * 0.1f + 0.05f, spotAt[2] + spotAt[5] * 0.1f, 1, 0.35f) }
    }
    private fun palms(dt: Float) {
        palmT += dt; val k = ease(26f, dt); val n = ease(12f, dt); palmK += ((if (palm) 1f else 0f) - palmK) * ease(if (palm) 16f else 9f, dt); if (palmK < 0.02f) { if (!palm) palmK = 0f; if (palmK == 0f) return }
        if (palm) for (i in 0..2) palmAt[i] += (spotAt[i] - palmAt[i]) * k
        for (i in 0..2) { palmN[i] += (goalN[i] - palmN[i]) * n; palmD[i] += (goalD[i] - palmD[i]) * n }
        fun unit(v: FloatArray) { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-4f); for (i in 0..2) v[i] /= l }
        unit(palmN); val dot = palmN[0] * palmD[0] + palmN[1] * palmD[1] + palmN[2] * palmD[2]; for (i in 0..2) p3[i] = palmD[i] - palmN[i] * dot; unit(p3)
        val s = HAND * (0.55f + 0.45f * palmK); val lift = 0.006f + 0.10f * (1f - palmK); val u = palmN
        // x = y × z ; y : la normale ; z : les doigts
        m[0] = (u[1] * p3[2] - u[2] * p3[1]) * s; m[1] = (u[2] * p3[0] - u[0] * p3[2]) * s; m[2] = (u[0] * p3[1] - u[1] * p3[0]) * s; m[3] = 0f; for (i in 0..2) { m[4 + i] = u[i] * s; m[8 + i] = p3[i] * s; m[12 + i] = palmAt[i] + u[i] * lift - p3[i] * 0.04f }; m[7] = 0f; m[11] = 0f; m[15] = 1f
        val h = kit ?: return; put(h.hand, m, 0.7f).tint[3] = 1f
    }
    /** Les objets des tours et leur mise en place ; seulement avec les nouveautés. */
    @Volatile private var kit: FriendProps? = null; private val stages = HashMap<Species, FriendStage>()

    // ---- ce qui vit
    private var mind: DinoMind? = null; private var plan = Plan.of(species); private var layers = if (Quality.light) FEW else MANY; private val skins = HashMap<Species, SkinMesh>(); private val props = HashMap<Species, DinoProps>(); private lateinit var room: DinoRoom
    private var laid = 0f; private var yaw = 24f; private var pitch = 13f; private var zoom = 1f; private var yawV = 0f; private var restT = 0f
    private val follow = FloatArray(3); private val p3 = FloatArray(3); private val r3 = FloatArray(3); private val e3 = FloatArray(3); private val uv = FloatArray(2); private val m = FloatArray(16); private val vm = FloatArray(16); private var fov = 50f
    private val aim = FloatArray(3); private var aimed = false; private val stem = rgb(0x8A6A3C)
    private val spots = HashMap<Species, FloatArray>()

    init { load() }
    override fun build() {
        room = DinoRoom(); sculpt(species); if (FRIENDS_NEW) Thread({ try { val t = System.nanoTime(); kit = FriendProps(); android.util.Log.i("dino", "kit in ${(System.nanoTime() - t) / 1000000} ms") } catch (e: Throwable) { android.util.Log.e("dino", "kit", e) } }, "dino-kit").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }
    private fun sculpt(s: Species) { if (synchronized(skins) { s in skins }) return; val t0 = System.nanoTime(); val p = Plan.of(s); val k = DinoMesh.of(s).mesh; val e = DinoProps(p); synchronized(skins) { spots[s] = FloatArray(56).also { a -> p.spots.copyInto(a, 0, 0, min(56, p.spots.size)) }; props[s] = e; skins[s] = k; able = skins.keys.toSet() }; android.util.Log.i("dino", "${s.key} sculpted in ${(System.nanoTime() - t0) / 1_000_000} ms") }
    /** Les autres, une fois la question de la caméra passée : sculpter prend de la mémoire, qui manque aux petits téléphones. */
    fun spare() { for (s in Species.shown) want(s, false) }
    private val line = ArrayDeque<Species>(); private var busy = false
    /** À sculpter en arrière-plan, l'un après l'autre ; [first] : l'enfant l'attend. */
    private fun want(s: Species, first: Boolean) {
        synchronized(line) { if (s in able) return; if (first) { line.remove(s); line.addFirst(s) } else if (s !in line) line.addLast(s); if (busy) return; busy = true }
        Thread({ while (true) { val n = synchronized(line) { line.removeFirstOrNull().also { if (it == null) busy = false } } ?: break; try { sculpt(n) } catch (t: Throwable) { android.util.Log.e("dino", "spare", t) } } }, "dino-spare").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    // ---- l'image de la caméra : un programme à part (texture « externe »)
    override val sources get() = listOf(
        "attribute vec2 aPos; varying vec2 vUV; void main() { vUV = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }" to
            "#extension GL_OES_EGL_image_external : require\nprecision highp float; varying vec2 vUV; uniform samplerExternalOES uCam; uniform mat4 uTexM; uniform vec4 uA; uniform vec2 uB;\n" +
                "void main() { vec2 q = uA.xy + uA.zw * vUV.x + uB * vUV.y; vec2 t = (uTexM * vec4(q, 0.0, 1.0)).xy; gl_FragColor = vec4(texture2D(uCam, t).rgb, 0.0); }",
        ToyShaders.LIT_VS to ToyShaders.CATCH_FS)
    private fun tie(c: DinoCamera) {
        if (oesGen != gen) { val id = IntArray(1); GLES20.glGenTextures(1, id, 0); oes = id[0]; oesGen = gen; tied = -1 }
        GLES20.glActiveTexture(CAM); if (tied == gen) return
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes)
        for (q in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, q, GLES20.GL_LINEAR)
        for (q in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, q, GLES20.GL_CLAMP_TO_EDGE)
        tied = gen; c.attach(oes)
    }
    override fun backdrop() {
        val c = lens; if (!real || c == null) return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false)
        val f = extra[0]; f.use(); GLES20.glActiveTexture(CAM); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oes); GLES20.glUniform1i(f.u("uCam"), CAM - GLES20.GL_TEXTURE0)
        GLES20.glUniformMatrix4fv(f.u("uTexM"), 1, false, c.matrix, 0); GLES20.glUniform4f(f.u("uA"), c.frame[0], c.frame[1], c.frame[2], c.frame[3]); GLES20.glUniform2f(f.u("uB"), c.frame[4], c.frame[5]); fullScreen(); GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        // l'ombre, posée sur le vrai sol
        val p = props[species]; val b = mind?.body
        if (p != null && b != null) {
            GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
            val k = extra[1]; lights(k, vp, eye[1]); val g = light.ground; GLES20.glUniform4f(k.u("uTint"), min(0.12f, g[0] * 0.12f), min(0.11f, g[1] * 0.11f), min(0.12f, g[2] * 0.13f), 0.46f); GLES20.glUniform4f(k.u("uMat"), 0.040f, 0f, 0f, 0f)
            M4.id(m); M4.move(m, b.x, 0.002f, b.z); M4.size(m, 2.5f); plain(k, p.ground, m); GLES20.glDisable(GLES20.GL_BLEND)
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
    }
    override fun skin(p: ToyProg, i: Item) {
        val q = plan; val f = q.face; val b = mind?.body ?: return; val o = q.coat; faceLook(q, b, look); GLES20.glUniform4fv(p.u("uSpot"), 14, spots[q.species]!!, 0)
        fun c(n: String, h: Long) = GLES20.glUniform3f(p.u(n), ((h shr 16) and 255) / 255f, ((h shr 8) and 255) / 255f, (h and 255) / 255f)
        c("uSpotA", q.dark); c("uSpotB", q.light); c("uInk", q.ink); c("uBrowInk", q.brow)
        if (o != null) { c("uMark", o.mark); c("uTrimA", o.trimA); c("uTrimB", o.trimB); GLES20.glUniform1f(p.u("uRoot"), 0.84f); GLES20.glUniform4f(p.u("uMuzzle"), 0f, f.mouth[1] + 0.06f, f.nose[2] - 0.12f, f.lip) } else GLES20.glUniform4f(p.u("uMuzzle"), 0f, 0f, 0f, 0f)
        hair(p, 0f)
        // la peau cède un peu sous la main
        val press = if (palm) palmK else 0f; GLES20.glUniform4f(p.u("uPress"), palmAt[0], palmAt[1], palmAt[2], if (press > 0.05f) 0.13f else 0f); GLES20.glUniform3f(p.u("uPressN"), -palmN[0] * 0.026f * press, -palmN[1] * 0.026f * press, -palmN[2] * 0.026f * press)
        GLES20.glUniform4fv(p.u("uFace"), 11, look, 0)
    }
    override fun hair(p: ToyProg, h: Float) { val o = plan.coat; if (o == null) GLES20.glUniform4f(p.u("uCoat"), 0f, 0f, 0f, 0f) else GLES20.glUniform4f(p.u("uCoat"), o.long, o.fine, h, o.lay) }
    private val look = FloatArray(44)

    // ---- une image
    override fun frame(dt: Float) {
        while (true) (todo.poll() ?: break)()
        val asp = viewW.toFloat() / viewH
        if (!look(dt, asp)) { M4.id(vm); camera(vm, 0f, 2f, 0f, 50f, 0.1f, 60f); shadowBox(0f, 0.5f, 0f, 3f); if (!real) drawRoom(); return }
        val skin = synchronized(skins) { skins[species] }; plan = Plan.of(species)
        if (skin == null) stage = Stage.SEEK
        // le rond au sol, là où l'on regarde : c'est là que l'œuf se posera
        aimed = false
        if (mind == null && skin != null) { aimed = spot(0.5f, 0.56f, asp, aim); stage = if (aimed) Stage.AIM else Stage.SEEK }
        val md = mind
        if (md != null) { live(md, dt, asp); drawAnimal(md, skin!!); if (FRIENDS_NEW) { palms(dt); md.acts?.let { a -> val h = kit; if (h != null) stages.getOrPut(species) { FriendStage(h, props[species]!!.crate) }.set(a, md.body, clock) { s, f, g -> put(s, f, g) } } } } else away = Float.NaN
        lighting(md)
        if (!real) drawRoom()
        if (aimed) { val k = 1f + 0.06f * sin(clock * 3.4f); M4.id(m); M4.move(m, aim[0], 0.004f, aim[2]); M4.size(m, 1.25f * k); put(props[species]!!.ring, m, casts = false).also { it.tint[0] = 1f; it.tint[1] = 0.52f; it.tint[2] = 0.16f; it.tint[3] = 1f } }
        fly(dt)
    }

    /** Place la caméra. Faux : on attend sa première image. */
    private fun look(dt: Float, asp: Float): Boolean {
        val p = pose; val c = lens; val b = mind?.body
        if (p != null && c != null) {
            tie(c)
            if (c.failed) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0); pose = null; lens = null; lost = true; real = false; restart() }
            else {
                p.hold(mind != null); val ok = p.update(dt, viewW, viewH); GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                if (!ok) { real = false; return false }
                real = true; System.arraycopy(p.view, 0, vm, 0, 16); for (i in 12..14) vm[i] *= UNITS; fov = p.fov; for (i in 0..2) e3[i] = p.eye[i] * UNITS
                camera(vm, e3[0], e3[1], e3[2], fov, 0.12f, 60f); return true
            }
        }
        real = false
        // ---- le salon : on tourne autour du tapis, un doigt suffit
        if (grab != 2) { yaw += yawV * dt; yawV *= 1f - ease(3.5f, dt) }
        restT += dt; val k = ease(1.8f + 4f * nearS, dt); val top = 0.42f * plan.tall + (if (plan.species == Species.DIP) 0.12f else 0.10f)
        follow[0] += ((b?.x ?: 0f) * lerp(TRACK, 1f, nearS) - follow[0]) * k; follow[1] += ((if (mind == null || mood == Mood.EGG) 0.48f else top) - follow[1]) * k; follow[2] += ((b?.z ?: 0f) * lerp(TRACK, 1f, nearS) - follow[2]) * k
        // pour la photo, on s'approche un peu
        if (mind?.mood != Mood.POSE) near = 0f; nearS += (near - nearS) * ease(4f, dt)
        val want = (if (asp < 1f) 5.7f else 5.3f) / zoom * (1f - 0.42f * nearS); val f0 = if (asp < 1f) lerp(62f, 46f, ((asp - 0.45f) / 0.5f).coerceIn(0f, 1f)) else 37f; val sway = sin(clock * 0.23f) * 1.6f
        val cp = cos(pitch * RAD); val sx = sin((yaw + sway) * RAD) * cp; val sz = cos((yaw + sway) * RAD) * cp; val sy = sin(pitch * RAD)
        // sans traverser les murs ni le canapé : la caméra s'approche, et l'objectif s'élargit d'autant
        var d = want; val zMin = if (sy * want + follow[1] > 3.0f) -5.4f else -4.0f
        if (sx > 0.01f) d = min(d, (4.2f - follow[0]) / sx) else if (sx < -0.01f) d = min(d, (-5.6f - follow[0]) / sx); if (sz > 0.01f) d = min(d, (5.2f - follow[2]) / sz) else if (sz < -0.01f) d = min(d, (zMin - follow[2]) / sz)
        d = max(1.8f, d); fov = (2f * atan(tan(f0 * 0.5f * RAD) * want / d) / RAD).coerceIn(20f, 84f); fov = min(fov, 2f * atan(tan(f0 * 0.5f * RAD) * 1.45f) / RAD)
        e3[0] = follow[0] + sx * d; e3[1] = follow[1] + sy * d; e3[2] = follow[2] + sz * d
        // les boutons prennent de la place : l'image glisse pour que l'animal reste au milieu de ce qui se voit
        if (veilX != 0f || veilY != 0f) { val h = tan(fov * 0.5f * RAD) * d; panX += ((if (mind != null) veilX else 0f) - panX) * ease(3f, dt); panY += ((if (mind != null) veilY else 0f) - panY) * ease(3f, dt); val a = (yaw + sway) * RAD; val gx = panX * h * asp; val gy = -panY * h
            e3[0] += cos(a) * gx; e3[2] -= sin(a) * gx; e3[1] += gy; camera(e3[0], e3[1], e3[2], follow[0] + cos(a) * gx, follow[1] + gy, follow[2] - sin(a) * gx, fov, 0.12f, 40f); System.arraycopy(view, 0, vm, 0, 16); return true }
        camera(e3[0], e3[1], e3[2], follow[0], follow[1], follow[2], fov, 0.12f, 40f); System.arraycopy(view, 0, vm, 0, 16)
        return true
    }

    private var panX = 0f; private var panY = 0f; /** Ce que la caméra suit de ses pas : presque tout, pour qu'il reste au milieu et devant le gros ballon. */ private val TRACK = if (FRIENDS_NEW) 0.85f else 0.55f
    /** Le point du sol sous ce point de l'écran ; faux s'il est trop loin, trop près ou hors du tapis. */
    private fun spot(x: Float, y: Float, asp: Float, out: FloatArray): Boolean {
        if (!touch(vm, e3, fov, asp, x, y, 0f, out)) return false
        if (!real) { val r = sqrt(out[0] * out[0] + out[2] * out[2]); if (r > ROAM) { out[0] *= ROAM / r; out[2] *= ROAM / r }; return true }
        val dx = out[0] - e3[0]; val dz = out[2] - e3[2]; val d = sqrt(dx * dx + dz * dz); return d in 0.5f..9f
    }

    private fun tap(x: Float, y: Float) {
        val asp = viewW.toFloat() / viewH; val md = mind
        if (md == null) { if (synchronized(skins) { species !in skins } || !spot(x, y, asp, p3)) return
            val b = DinoBody(Plan.of(species)); val n = DinoMind(b); n.knocksWanted = knocks; n.childX = e3[0]; n.childY = e3[1]; n.childZ = e3[2]; n.lay(p3[0], p3[2]); laid = 0f; knocked = 0; mood = Mood.EGG; mind = n; stage = Stage.EGG; cues.add(Cue.HOP); return }
        when {
            md.leaf -> { leafAt[0] = x; leafAt[1] = y.coerceIn(0.2f, 0.85f) }
            md.mood == Mood.EGG -> if (laid > 0.5f) md.knock()
            grab == 1 -> { md.pet(0.2f, x - 0.5f); puff(x, y) }
            spot(x, y, asp, p3) -> { md.goTo(p3[0], p3[2]); burst(p3[0], 0.02f, p3[2], 5, 0.5f) }
        }
    }
    /** Le doigt touche-t-il l'animal ? Cinq boules, un peu plus grosses que lui (petits doigts). */
    private fun onSkin(x: Float, y: Float): Boolean {
        val b = mind?.body ?: return false; ray(vm, fov, viewW.toFloat() / viewH, x, y, r3); val s = b.size
        fun ball(px: Float, py: Float, pz: Float, r: Float): Boolean { val dx = px - e3[0]; val dy = py - e3[1]; val dz = pz - e3[2]; val t = dx * r3[0] + dy * r3[1] + dz * r3[2]; return t > 0f && dx * dx + dy * dy + dz * dz - t * t < r * r }
        val a = b.belly; val c = b.crown; val q = b.snout
        return ball(a[0], a[1], a[2], 0.50f * s) || ball(c[0], c[1] - 0.15f * s, c[2], 0.44f * s) || ball(q[0], q[1], q[2], 0.26f * s) || ball((a[0] + c[0]) / 2f, (a[1] + c[1]) / 2f, (a[2] + c[2]) / 2f, 0.34f * s) || ball(a[0] - sin(b.yaw * RAD) * 0.6f * s, a[1], a[2] - cos(b.yaw * RAD) * 0.6f * s, 0.34f * s)
    }

    private fun live(md: DinoMind, dt: Float, asp: Float) {
        val b = md.body; laid += dt; md.childX = e3[0]; md.childY = e3[1]; md.childZ = e3[2]
        if (real) {
            // appelé, il s'arrête là où on le voit en entier, au-dessus des boutons : plus loin si le téléphone regarde devant
            val dn = atan2(vm[6], sqrt(vm[2] * vm[2] + vm[10] * vm[10])) + atan((if (FRIENDS_NEW) 0.10f else 0.22f) * tan(fov * 0.5f * RAD))
            md.close = if (dn < 0.1f) 4.4f else ((e3[1] - 0.5f * plan.tall) / tan(min(dn, 1.4f))).coerceIn(if (FRIENDS_NEW) 1.7f else 2.5f, 4.4f); md.roam = 1.7f
            // deux rangées de boutons : son coin à lui est toujours plus loin qu'elles, et il y retourne s'il est venu trop près
            if (FRIENDS_NEW && md.mood != Mood.EGG) { md.roam = 1f; val hx = md.homeX - e3[0]; val hz = md.homeZ - e3[2]; val l = sqrt(hx * hx + hz * hz).coerceAtLeast(0.05f); if (l < md.close) { md.homeX = e3[0] + hx / l * md.close; md.homeZ = e3[2] + hz / l * md.close }
                val bx = b.x - e3[0]; val bz = b.z - e3[2]; if (md.mood == Mood.IDLE && bx * bx + bz * bz < md.close * md.close * 0.56f) md.goTo(md.homeX, md.homeZ) }
            // devant soi, à plat ; téléphone presque à la verticale vers le sol : le haut de l'écran fait foi
            var fx = -vm[2]; var fz = -vm[10]; var l = sqrt(fx * fx + fz * fz); if (l < 0.25f) { fx = vm[1]; fz = vm[9]; l = sqrt(fx * fx + fz * fz) }
            if (l > 0.01f) { md.frontX = fx / l; md.frontZ = fz / l }
        } else {
            md.frontX = 0f; md.frontZ = 0f
            // au salon, il reste sur le tapis
            md.roam = 1.2f; md.close = max(2.2f, sqrt(e3[0] * e3[0] + e3[2] * e3[2]) - 1.35f); val r = sqrt(md.homeX * md.homeX + md.homeZ * md.homeZ); if (r > 0.9f) { md.homeX *= 0.9f / r; md.homeZ *= 0.9f / r } }
        if (md.leaf) {
            // la branche est tendue vers ce point de l'écran, à hauteur de sa bouche
            val lv = plan.rig.mouth
            if (!touch(vm, e3, fov, asp, leafAt[0], leafAt[1], lv, p3)) { ray(vm, fov, asp, leafAt[0], leafAt[1], p3); for (i in 0..2) p3[i] = e3[i] + p3[i] * 3f; p3[1] = lv }
            if (real) { val dx = p3[0] - e3[0]; val dz = p3[2] - e3[2]; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f); val k = d.coerceIn(1.1f, 3.5f) / d; p3[0] = e3[0] + dx * k; p3[2] = e3[2] + dz * k }
            else { val r = sqrt(p3[0] * p3[0] + p3[2] * p3[2]); if (r > 2.1f) { p3[0] *= 2.1f / r; p3[2] *= 2.1f / r } }
            // le repas reste du côté de l'enfant : son ami ne lui tourne jamais le dos pour manger
            if (FRIENDS_NEW) { val ux = e3[0] - b.x; val uz = e3[2] - b.z; val l = sqrt(ux * ux + uz * uz).coerceAtLeast(0.01f); val lack = plan.rig.reach - ((p3[0] - b.x) * ux + (p3[2] - b.z) * uz) / l; if (lack > 0f) { p3[0] += ux / l * lack; p3[2] += uz / l * lack } }
            val k = ease(9f, dt); if (!leafOut) { md.leafX = p3[0]; md.leafY = p3[1]; md.leafZ = p3[2] } else { md.leafX += (p3[0] - md.leafX) * k; md.leafY += (p3[1] - md.leafY) * k; md.leafZ += (p3[2] - md.leafZ) * k }
        }
        val before = md.mood; md.update(dt); mood = md.mood; knocked = md.knocks; leafOut = md.leaf; if (md.mood != Mood.EGG) stage = Stage.ALIVE
        if (before == Mood.EGG && md.mood == Mood.HATCH) { if (plan.species.egg) shells(b); burst(b.x, 0.5f, b.z, 14, 1.4f) }
        while (true) { val c = md.poll() ?: break
            when (c) { Cue.MUNCH -> crumbs(b.snout); Cue.COO, Cue.HATCHED, Cue.YUM -> burst(b.crown[0], b.crown[1], b.crown[2], 6, 0.8f); else -> if (FRIENDS_NEW) effect(c, md) }
            if (cues.size < 40) cues.add(c) }
        // hors de l'image ? une flèche dira de quel côté tourner
        val h = b.belly; val x = vm[0] * h[0] + vm[4] * h[1] + vm[8] * h[2] + vm[12]; val y = vm[1] * h[0] + vm[5] * h[1] + vm[9] * h[2] + vm[13]; val z = -(vm[2] * h[0] + vm[6] * h[1] + vm[10] * h[2] + vm[14]); val t = tan(fov * 0.5f * RAD)
        away = if (stage == Stage.EGG) (if (z > 0.1f && abs(x) < z * t * asp && abs(y) < z * t) Float.NaN else atan2(-y, x) / RAD) else if (z > 0.1f && abs(x) < z * t * asp * 1.15f && abs(y) < z * t * 1.1f) Float.NaN else atan2(-y, x) / RAD
    }

    private fun drawAnimal(md: DinoMind, skin: SkinMesh) {
        val b = md.body; val pr = props[species]!!; val box = pr.crate
        if (box != null && (md.mood == Mood.EGG || md.mood == Mood.HATCH && md.age < 2.15f)) crate(box, md)
        if (md.mood == Mood.EGG && box == null) {
            // l'œuf tombe d'un rien, rebondit, puis se balance sur sa base
            val u = laid / 0.42f; val y = if (u < 1f) 0.9f * (1f - u * u) else if (u < 1.8f) 0.10f * sin((u - 1f) / 0.8f * PI.toFloat()) else 0f; val sq = if (u in 1f..1.3f) 1f - 0.12f * sin((u - 1f) / 0.3f * PI.toFloat()) else 1f; val w = md.wobble
            M4.id(m); M4.move(m, b.x, y, b.z); M4.ry(m, b.yaw); M4.rz(m, sin(clock * 21f) * 9f * w); M4.rx(m, cos(clock * 17f) * 5f * w); M4.size(m, 1f / sqrt(sq), sq, 1f / sqrt(sq))
            put(pr.egg, m, 0.7f); for (k in 0 until min(3, if (knocks <= 1) md.knocks else md.knocks * 3 / knocks)) put(pr.cracks[k], m, casts = false)
        } else if (md.mood != Mood.EGG) { M4.id(m); put(skin, m, 0.85f).also { it.bones = b.bones; it.layers = if (plan.coat != null) layers else 0 } }
        val toy = md.game?.toy
        if (toy != null && toy.size > 0f) pr.toy?.let { k -> M4.id(m); M4.move(m, toy.x, toy.y - Toy.RADIUS * (1f - toy.size), toy.z); M4.mul(m2, 0, m, toy.turn); M4.size(m2, toy.size); put(k, m2, 0.4f) }
        if (md.leaf) {
            val dx = e3[0] - md.leafX; val dy = e3[1] - 0.9f - md.leafY; val dz = e3[2] - md.leafZ
            M4.id(m); M4.move(m, md.leafX, md.leafY, md.leafZ); M4.aim(m, 0f, -1f, 0f, dx, dy, dz); M4.rz(m, sin(clock * 1.7f) * 4f); M4.move(m, 0f, -0.30f, 0f); put(pr.leaves[md.bites.coerceIn(0, 3)], m, 0.8f)
            // la longue tige part de la main de l'enfant, en bas de l'écran
            M4.point(m, 0f, -0.41f, 0f, p3); val hx = e3[0] - vm[2] * 0.9f - vm[1] * 0.75f + vm[0] * 0.10f; val hy = e3[1] - vm[6] * 0.9f - vm[5] * 0.75f + vm[4] * 0.10f; val hz = e3[2] - vm[10] * 0.9f - vm[9] * 0.75f + vm[8] * 0.10f
            hose(p3[0], p3[1], p3[2], (p3[0] + hx) / 2f, (p3[1] + hy) / 2f - 0.12f, (p3[2] + hz) / 2f, hx, hy, hz, 0.022f, 0.012f, stem, 0.3f)
        }
        val s = light.balls; java.util.Arrays.fill(s, 0f)
        fun ball(i: Int, x: Float, y: Float, z: Float, r: Float) { s[i * 4] = x; s[i * 4 + 1] = y; s[i * 4 + 2] = z; s[i * 4 + 3] = r }
        // boules d'ombre pour le sol seulement : l'ombre propre de la peau est déjà peinte
        if (md.mood == Mood.EGG) ball(0, b.x, 0.36f, b.z, if (box != null) 0.40f else 0.33f)
        // couché sur le dos, il cache le ciel au tapis tout contre lui
        val laying = ((abs(b.tip) - 30f) / 40f).coerceIn(0f, 1f)
        if (FRIENDS_NEW && laying > 0f && md.mood != Mood.EGG) for (i in 0..2) { val o = (if (i == 0) Bones.HIPS else if (i == 1) Bones.CHEST else Bones.HEAD) * 16; val y = LAYING[i] * plan.tall; val q = b.bones; ball(2 + i, q[o + 4] * y + q[o + 12], q[o + 5] * y + q[o + 13] + 0.02f, q[o + 6] * y + q[o + 14], 0.19f * laying) }
        if (toy != null && toy.size > 0.5f && !real) ball(1, toy.x, toy.y, toy.z, Toy.RADIUS)
    }
    private val m2 = FloatArray(16); private val at4 = FloatArray(16)
    /** Le carton : il tombe d'un rien, remue quand on toque ; puis les rabats se lèvent, les côtés tombent, et il s'efface. */
    private fun crate(c: Crate, md: DinoMind) {
        val b = md.body; val w = md.wobble; val u = laid / 0.42f; val egg = md.mood == Mood.EGG; val rx = if (egg) cos(clock * 17f) * 2.2f * w else 0f; val rz = if (egg) sin(clock * 21f) * 3.4f * w else 0f
        val y = (if (u < 1f) 0.9f * (1f - u * u) else if (u < 1.5f) 0.04f * sin((u - 1f) / 0.5f * PI.toFloat()) else 0f) + abs(sin(rz * RAD)) * Crate.HX + abs(sin(rx * RAD)) * Crate.HZ
        val fall = if (egg) 0f else 90f * smooth(0.10f, 0.50f, md.age).let { it * it }; val up = if (egg) 11f * w * abs(sin(clock * 13f)) else 178f * smooth(0f, 0.24f, md.age); val s = if (egg) 1f else 1f - smooth(1.55f, 2.1f, md.age); if (s < 0.02f) return
        M4.id(m); M4.move(m, b.x, y, b.z); M4.ry(m, b.yaw); M4.rz(m, rz); M4.rx(m, rx); M4.size(m, s); put(c.base, m, 0.2f)
        for (i in 0..3) { c.place(m, i, fall, m2); put(if (i < 2) c.long else c.short, m2, 0.2f); c.lid(m2, i, if (i < 2 || !egg) up else 0f, at4); put(if (i < 2) c.lidLong else c.lidShort, at4, 0.2f) }
    }

    private fun lighting(md: DinoMind?) {
        val l = light; val b = md?.body
        if (real) {
            val c = pose!!.light; l.set(l.keyDir, 0.34f, 0.90f, 0.28f); l.set(l.keyCol, 1.95f * c[0], 1.90f * c[1], 1.85f * c[2]); l.set(l.sky, 0.66f * c[0], 0.68f * c[1], 0.72f * c[2]); l.set(l.ground, 0.60f * c[3], 0.58f * c[4], 0.56f * c[5]); l.set(l.rim, 0.16f * c[0], 0.17f * c[1], 0.18f * c[2])
            l.expo = 0.62f; l.fogK = 0f; l.grade[0] = 0.35f; l.grade[1] = 0f; l.grade[2] = 1f; l.blurFar = 0f; l.blurNear = 0f
            shadowBox(b?.x ?: 0f, 0.5f, b?.z ?: 0f, 2.6f)
        } else {
            l.set(l.keyDir, -0.62f, 0.86f, 0.42f); l.set(l.keyCol, 2.35f, 2.12f, 1.80f); l.set(l.sky, 0.64f, 0.63f, 0.68f); l.set(l.ground, 0.46f, 0.37f, 0.30f); l.set(l.rim, 0.22f, 0.20f, 0.20f)
            l.expo = 0.62f; l.fogK = 0f; l.grade[0] = 0.75f; l.grade[1] = 0.22f; l.grade[2] = 1.08f
            val dx = (b?.x ?: 0f) - e3[0]; val dy = 0.6f - e3[1]; val dz = (b?.z ?: 0f) - e3[2]; val d = sqrt(dx * dx + dy * dy + dz * dz); l.focusNear = d - 1.5f; l.focusFar = d + 1.7f; l.blurNear = 0.7f; l.blurFar = 0.26f
            shadowBox(0f, 0.6f, 0f, 3.7f)
        }
    }
    private fun drawRoom() {
        M4.id(m); put(room.floor, m, 0.1f, casts = false).also { it.gloss = 1f }; put(room.felt, m, 0.2f, casts = false).kind = 2f
        for (s in room.solids) put(s, m, 0.25f); put(room.sky, m, 0f, casts = false)
        // un jouet qui passerait entre l'enfant et son ami rentre dans le sol, le temps que la caméra tourne
        val gx = follow[0] - e3[0]; val gz = follow[2] - e3[2]; val far = sqrt(gx * gx + gz * gz).coerceAtLeast(0.1f)
        for (t in room.toys) { val s = if (FRIENDS_NEW && mind != null) 1f - smooth(0.10f, 0.75f, far - ((t.x - e3[0]) * gx + (t.z - e3[2]) * gz) / far) else 1f; if (s > 0.02f) { M4.id(m); M4.move(m, t.x, -DinoRoom.RUG, t.z); M4.size(m, s); put(t.mesh, m, 0.25f) } }
        M4.id(m)
        M4.move(m, -DinoRoom.HALF + 0.12f, 0f, 0f); M4.ry(m, 90f)
        put(room.cloth, m, 0.8f, casts = false).also { it.twoSided = true; it.wave[0] = 0.05f; it.wave[1] = 2.6f; it.wave[2] = clock * 0.8f; it.wave[3] = 1f }
    }

    // ---- éclats : coquilles, miettes du repas, étincelles
    private class Bit { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var a = 0f; var va = 0f; var life = 0f; var all = 1f; var s = 1f; var kind = 0; var r = 1f; var g = 1f; var b = 1f }
    private val bits = Array(if (!FRIENDS_NEW) 80 else if (Quality.light) 60 else 140) { Bit() }; private var at = 0; private val rnd = Random(3)
    private fun bit(kind: Int, x: Float, y: Float, z: Float, life: Float, s: Float): Bit { val b = bits[at]; at = (at + 1) % bits.size; b.kind = kind; b.x = x; b.y = y; b.z = z; b.life = life; b.all = life; b.s = s; b.a = rnd.nextFloat() * 360f; b.va = (rnd.nextFloat() - 0.5f) * 700f; return b }
    private fun shells(b: DinoBody) { for (i in 0 until 16) { val a = i * 2.4f; val h = 0.15f + 0.75f * ((i * 7) % 16) / 16f; val r = DinoProps.radius(h); val q = bit(0, b.x + cos(a) * r, h, b.z + sin(a) * r, 5f, 1.15f + rnd.nextFloat() * 0.6f); val v = 0.9f + rnd.nextFloat() * 0.8f; q.vx = cos(a) * v; q.vz = sin(a) * v; q.vy = 1.6f + rnd.nextFloat() * 1.8f } }
    private fun crumbs(p: FloatArray) { for (i in 0 until 7) { val q = bit(1, p[0], p[1], p[2], 1.1f, 0.045f + rnd.nextFloat() * 0.03f); q.vx = (rnd.nextFloat() - 0.5f) * 1.6f; q.vz = (rnd.nextFloat() - 0.5f) * 1.6f; q.vy = 0.5f + rnd.nextFloat(); val c = crumb; if (c == null) { q.r = 0.45f + rnd.nextFloat() * 0.2f; q.g = 0.80f; q.b = 0.32f } else { val k = 0.85f + rnd.nextFloat() * 0.35f; q.r = c[0] * k; q.g = c[1] * k; q.b = c[2] * k } } }
    private val crumb get() = crumbColour(plan.species)
    private fun burst(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = rnd.nextFloat() * 6.28f; val q = bit(2, x, y, z, 0.7f + rnd.nextFloat() * 0.5f, 0.11f + rnd.nextFloat() * 0.09f); q.vx = cos(a) * v * (0.4f + rnd.nextFloat()); q.vz = sin(a) * v * (0.4f + rnd.nextFloat()); q.vy = v * (0.6f + rnd.nextFloat()); q.r = 1f; q.g = 0.86f; q.b = 0.45f } }
    /** Ce que les tours font voler : feuilles, gouttes, bulles, nuage. */
    private fun effect(c: Cue, md: DinoMind) {
        val a = md.acts ?: return; val b = md.body; val s = sin(b.yaw * RAD); val k = cos(b.yaw * RAD); fun r() = rnd.nextFloat() - 0.5f
        val x = a.thingX; val z = a.thingZ
        fun drops(n: Int, px: Float, py: Float, pz: Float, out: Float, up: Float, wide: Float) { for (i in 0 until n) { val g = rnd.nextFloat() * 6.28f; val q = bit(4, px + cos(g) * wide, py, pz + sin(g) * wide, 1.6f, 0.016f + rnd.nextFloat() * 0.022f); val v = out * (0.4f + rnd.nextFloat()); q.vx = cos(g) * v; q.vz = sin(g) * v; q.vy = up * (0.5f + rnd.nextFloat() * 0.8f) } }
        when (c) {
            Cue.LEAVES -> for (i in 0 until 12) { val q = bit(3, x + r() * 0.8f, 0.9f + rnd.nextFloat() * 0.7f, z + r() * 0.8f, 3f, 0.9f + rnd.nextFloat() * 0.4f); q.vy = -0.4f; q.vx = r() * 0.5f; q.vz = r() * 0.5f }
            Cue.DIG -> for (i in 0 until (if (a.leafy) 1 else 5)) { val q = bit(3, x + r() * 0.4f, 0.22f, z + r() * 0.4f, 2.6f, 0.9f + rnd.nextFloat() * 0.5f); val v = 0.6f + rnd.nextFloat() * 1.3f; q.vx = -s * v + r() * 1.6f; q.vz = -k * v + r() * 1.6f; q.vy = 1.9f + rnd.nextFloat() * 1.5f }
            Cue.SPLASH -> drops(9, x, 0.30f, z, 0.9f, 1.9f, 0.4f); Cue.SPLASHBIG -> drops(34, x, 0.32f, z, 1.5f, 2.9f, 0.55f); Cue.DRIP -> drops(12, b.x, 0.45f, b.z, 0.4f, 0.8f, 0.25f)
            Cue.WET -> drops(26, b.x, 0.55f, b.z, 2.1f, 1.7f, 0.2f)
            Cue.FOAM -> for (i in 0 until 6) { val q = bit(5, x + r() * 0.9f, 0.4f, z + r() * 0.9f, 2.2f + rnd.nextFloat(), 0.05f + rnd.nextFloat() * 0.05f); q.vx = r() * 0.3f; q.vz = r() * 0.3f; q.vy = 0.35f + rnd.nextFloat() * 0.3f }
            Cue.PUFF -> { val p = b.snout; for (i in 0 until 5) { val q = bit(6, p[0] + s * 0.05f, p[1] - 0.02f, p[2] + k * 0.05f, 2.1f + i * 0.12f, 0.095f + 0.040f * rnd.nextFloat()); val v = 0.95f - i * 0.15f; q.vx = s * v + r() * 0.5f; q.vz = k * v + r() * 0.5f; q.vy = 0.04f + rnd.nextFloat() * 0.12f; q.va *= 0.06f } }
            Cue.SPARKLE -> { val p = b.snout; burst(p[0] + s * 0.1f, p[1], p[2] + k * 0.1f, 14, 0.9f) }
            Cue.THUD, Cue.HAPPY -> burst(b.crown[0], b.crown[1], b.crown[2], if (c == Cue.THUD) 7 else 3, 0.7f)
            else -> {}
        }
    }
    private var puffAt = 0f
    private fun puff(x: Float, y: Float) { if (clock - puffAt < 0.09f) return; puffAt = clock; val b = mind?.body ?: return; ray(vm, fov, viewW.toFloat() / viewH, x, y, r3); val dx = b.belly[0] - e3[0]; val dy = b.belly[1] - e3[1]; val dz = b.belly[2] - e3[2]; val d = sqrt(dx * dx + dy * dy + dz * dz) - 0.55f; burst(e3[0] + r3[0] * d, e3[1] + r3[1] * d, e3[2] + r3[2] * d, 1, 0.35f) }
    private fun fly(dt: Float) {
        for (b in bits) { if (b.life <= 0f) continue; b.life -= dt; val g = when (b.kind) { 2 -> 0.6f; 3 -> 2.6f; 5 -> 0f; 6 -> -0.22f; else -> 7f }; b.vy -= g * dt; if (b.kind == 3) { val h = 1f - min(1f, dt * 1.5f); b.vx *= h; b.vz *= h; b.vy = max(b.vy, -0.9f) } else if (b.kind == 6) { val h = 1f - min(1f, dt * 2.3f); b.vx *= h; b.vz *= h }; b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt; b.a += b.va * dt
            if (b.kind == 4 && b.y < 0.02f && b.vy < 0f) { b.life = 0f; continue }
            if ((b.kind < 2 || b.kind == 3) && b.y < 0.02f && b.vy < 0f) { b.y = 0.02f; b.vy = if (b.vy < -1f) -b.vy * 0.3f else 0f; b.vx *= 0.5f; b.vz *= 0.5f; b.va *= 0.3f; if (abs(b.vy) < 0.1f) { b.vx = 0f; b.vz = 0f; b.va = 0f } }
            if (b.kind == 0) { val s = b.s * min(1f, b.life / 0.6f); if (s > 0.01f) { val flat = if (b.vy == 0f && b.y <= 0.021f) 0f else 1f; M4.id(m); M4.move(m, b.x, b.y, b.z); M4.ry(m, b.a); M4.rx(m, b.a * 0.7f * flat); M4.size(m, s); put(props[species]!!.shard, m, 0.6f).twoSided = true } }
            val h = kit; if (h != null && b.kind >= 3 && b.kind != 5) { val u = 1f - b.life / b.all; M4.id(m); M4.move(m, b.x, b.y, b.z); M4.ry(m, b.a)
                when (b.kind) { 3 -> { val on = b.vy == 0f && b.y <= 0.021f; M4.rx(m, if (on) 86f else b.a * 0.8f); M4.size(m, b.s * min(1f, b.life / 0.5f)); put(h.leaf[(b.s * 97f).toInt() and 3], m, 0.6f).twoSided = true }
                    4 -> { M4.size(m, b.s, b.s * 1.25f, b.s); put(h.drop, m, 0.6f, casts = false) }
                    else -> { M4.size(m, b.s * smooth(0f, 0.18f, u) * (1f + 0.9f * u) * (1f - smooth(0.62f, 1f, u))); put(h.cloud, m, 0.9f, casts = false) } } }
        }
    }
    override fun glow() {
        var any = false
        for (b in bits) { if (b.life <= 0f || b.kind == 0 || b.kind == 3 || b.kind == 4 || b.kind == 6) continue; any = true; val k = min(1f, b.life / b.all * 1.6f)
            if (b.kind == 5) sprite(b.x + 0.03f * sin(b.life * 5f + b.a), b.y, b.z, b.s, 0.92f, 0.97f, 1f, 0.75f * k, 1f)
            else if (b.kind == 1) { val a = b.a * RAD; val s = b.s; solid.quad(b.x, b.y, b.z, right[0] * cos(a) * s, sin(a) * s, right[2] * cos(a) * s, up[0] * s * 0.5f, 0.35f * s, up[2] * s * 0.5f, 0f, 1f, 0f, 0f, 0f, 1f, 1f, b.r, b.g, b.b, k, 4f) } else sprite(b.x, b.y, b.z, b.s * (0.6f + 0.4f * k), b.r, b.g, b.b, 0.9f * k, 3f, b.a * RAD * 0.2f) }
        val md = mind
        // il dort : de petites bulles de souffle
        if (md != null && md.mood == Mood.SLEEP && md.age > 3f) { val h = md.body.snout; for (i in 0..1) { val u = ((clock * 0.28f + i * 0.5f) % 1f); sprite(h[0] + right[0] * 0.12f * u + 0.04f * sin(u * 7f), h[1] + 0.06f + u * 0.55f, h[2] + right[2] * 0.12f * u, 0.05f + 0.07f * u, 0.85f, 0.93f, 1f, 0.55f * sin(u * PI.toFloat()), 1f); any = true } }
        // le point rouge, à plat sur le tapis
        md?.acts?.let { a -> if (a.thing == Thing.DOT && a.show > 0f) { any = true; for (i in 0..1) { val s = (if (i == 0) 0.15f else 0.055f) * a.show * (1f + 0.08f * sin(clock * 13f)); soft.quad(a.thingX, 0.012f + 0.004f * i, a.thingZ, s, 0f, 0f, 0f, 0f, -s, 0f, 1f, 0f, 0f, 0f, 1f, 1f, 1f, if (i == 0) 0.10f else 0.62f, if (i == 0) 0.10f else 0.55f, if (i == 0) 0.85f else 1f, 1f) } } }
        if (any) drawFx()
    }

    companion object { /** Rayon du tapis où l'on peut poser l'œuf ou l'envoyer. */ const val ROAM = 1.7f
        /** Couches de poils : au mieux, au moins. */
        /** Longueur de la main, en unités. */
        private const val HAND = 0.44f
        /** Où poser les boules d'ombre le long du corps couché, en part de sa taille. */
        private val LAYING = floatArrayOf(0.36f, 0.54f, 0.78f)
        private const val MANY = 11; private const val FEW = 5
        /** L'image de la caméra a sa propre place : la carte d'ombre garde la première, sans se gêner. */
        private const val CAM = GLES20.GL_TEXTURE4
    }
}
