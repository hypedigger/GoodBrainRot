package com.goodbrainrot.app.ui.forest

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

private const val TAU = 6.2831853f

/**
 * Une scène du monde de la forêt : ses matières, ses animaux à poils, ses poussières, ses bruits, et un fil à part pour fabriquer les
 * habitants. Ce que partagent l'arène et les deux jeux d'enquête ; rien ici ne connaît les règles d'un jeu.
 *
 * Une scène écrit [build] (qui commence par [earth]), puis à chaque image : [beasts].clear(), la lumière ([ForestLight]), la caméra
 * ([diorama] ou camera), ses acteurs ([Actor.act] puis [cast]), son décor (put), et [dusts].
 * Rien n'est gardé d'un contexte OpenGL à l'autre hors des maillages, qui se renvoient d'eux-mêmes.
 */
internal abstract class ForestScene(private val name: String, protected val picture: (String) -> STex? = { null }) : ToyScene(name) {
    /** Bruits et vibrations : posés par l'écran. */
    @Volatile var sound: (String, Float, Float) -> Unit = { _, _, _ -> }
    @Volatile var buzz: (Boolean) -> Unit = {}

    override val matter get() = ForestShaders.WILD_FS
    override val sources get() = Beasts.SOURCES + listOf(ForestShaders.FAR_VS to ForestShaders.FAR_FS, ForestShaders.peltVs(false) to ForestShaders.HIDE_FS, ForestShaders.CARD_VS to ForestShaders.CARD_FS)
    override val brisk get() = true
    override val shadowSize get() = 1024

    // ------------------------------------------------------------------ fils à part
    /** Fabrique les habitants, un par un, sans gêner l'image. */
    protected val maker = Executors.newSingleThreadExecutor { r -> Thread(r, "$name-make").apply { isDaemon = true } }
    /** Les bruits partent d'un fil à eux : le système met parfois plusieurs millisecondes à les lancer. */
    private val ears = Executors.newSingleThreadExecutor { r -> Thread(r, "$name-ears").apply { isDaemon = true } }
    /** L'écran s'en va pour de bon. */
    open fun close() { maker.shutdown(); ears.shutdown() }
    open fun snd(k: String, v: Float = 1f, r: Float = 1f) { try { ears.execute { sound(k, v, r) } } catch (_: RejectedExecutionException) {} }
    protected fun later(block: () -> Unit) { try { maker.execute(block) } catch (_: RejectedExecutionException) {} }
    /** Fait venir des acteurs : leur maillage se fabrique en arrière-plan, ils apparaissent dès qu'il est prêt. */
    fun hire(vararg who: Actor) { for (a in who) later { if (a.beast == null && !maker.isShutdown) { val b = a.make(); warm(b.all); a.beast = b } } }

    // ------------------------------------------------------------------ les matières et les habitants de l'image
    val beasts = Beasts(); private lateinit var grain: Grain
    val sight = Sight()
    /** Au début de [build] : les grains dont tout est fait, et les petites formes des poussières. À appeler sur un fil quelconque, [b] n'est qu'à lui. */
    protected fun earth(b: MB = MB()) {
        grain = Grain()
        starM = take(b) { b.wild(LEAF, 0.35f, 0.10f) { b.paint(rgb(0xE6AE38)); b.puffy(0.30f, 50, 6, starEdge(1f)) } }
        heartM = take(b) { b.wild(LEAF, 0.15f, 0.05f) { b.paint(rgb(0xD4506A)); b.puffy(0.34f, 48, 7, heartEdge(1f)) } }
        noteM = take(b) { b.wild(SMOOTH, 0.10f, 0.06f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.push(); b.translate(-0.25f, -0.62f, 0f); b.rotate(22f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.36f, 0.26f, 0.2f, 12, 16); b.pop(); b.rope(floatArrayOf(0.06f, -0.6f, 0f, 0.06f, 0.1f, 0f, 0.06f, 0.85f, 0f), 0.085f, 0.085f, 10, 2); b.rope(floatArrayOf(0.06f, 0.85f, 0f, 0.40f, 0.62f, 0f, 0.46f, 0.22f, 0f), 0.11f, 0.05f, 10, 4) } }
        zedM = take(b) { b.wild(SMOOTH, 0.10f, 0.12f) { b.paint(rgb(0xBFD2FF)); b.rope(floatArrayOf(-0.6f, 0.7f, 0f, 0.6f, 0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(0.6f, 0.7f, 0f, -0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(-0.6f, -0.7f, 0f, 0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2) } }
        ballM = take(b) { b.wild(SMOOTH, 0.30f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0f, 0f, 1f, 1f, 1f, 12, 16, 2f) } }
    }
    protected fun take(b: MB, block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
    /** Ajoute un acteur à l'image, avec son ombre au sol ; [shells] sous 1 : moins de couches de poils (au loin, à plusieurs). */
    protected fun cast(a: Actor, shells: Float = 1f, tint: FloatArray? = null) { val b = a.beast ?: return; if (!a.rig.visible) return; beasts.add(a.rig, b, tint, 1f, shells)
        val l = light.balls; var k = 0; while (k < 5 && l[k * 8 + 3] > 0f) k++; if (k < 5) ball(k, a.rig) }
    /** Ombre de contact d'un animal, à la place [k] (0 à 4) de la liste. */
    protected fun ball(k: Int, r: Rig) { val b = light.balls; val o = k * 8; b[o] = r.chest[0]; b[o + 1] = r.chest[1]; b[o + 2] = r.chest[2]; b[o + 3] = r.trunkR; b[o + 4] = r.skull[0]; b[o + 5] = r.skull[1]; b[o + 6] = r.skull[2]; b[o + 7] = r.skullR }

    /** Soleil à contre-jour (direction), et part de soleil tamisé par les feuilles (0 : à l'intérieur). */
    protected val back = floatArrayOf(0.55f, 0.42f, -0.72f, 1f)
    override fun matters(p: ToyProg) { grain.noise.bind(gen, 1); grain.bindFur(gen, 2); GLES20.glUniform1i(p.u("uNoise"), 1); GLES20.glUniform4fv(p.u("uBack"), 1, back, 0) }
    override fun casts(sunVP: FloatArray) = beasts.shadows(extra[0], sunVP, gen)
    /** Les animaux d'abord : le décor qu'ils cachent n'est pas calculé. Ceux qui s'effacent viennent après lui. */
    override fun ahead() = beasts.draw(extra[1], extra[4], extra[2], gen, true) { lights(it, vp, eye[1]) }
    override fun solids() { beasts.draw(extra[1], extra[4], extra[2], gen, false) { lights(it, vp, eye[1]) } }
    /** Le fond peint, à dessiner au début de [solids] : seuls les pixels encore libres sont calculés. Son horizon se pose sur celui de la caméra, là où finit le sol. */
    protected fun painted(f: Backdrop?, slide: Float, dim: Float, hue: FloatArray? = null) {
        if (f == null) return; val hz = 12f; val x = eye[0] - view[2] * hz; val z = eye[2] - view[10] * hz; val w = vp[3] * x + vp[7] * eye[1] + vp[11] * z + vp[15]; val y = (vp[1] * x + vp[5] * eye[1] + vp[9] * z + vp[13]) / w
        for (i in 0..2) tone[i] = dim * (hue?.get(i) ?: 1f); f.draw(extra[3], gen, viewW.toFloat() / viewH, 0.5f - y * 0.5f, slide, tone)
    }
    private val tone = FloatArray(3)
    /** Après la caméra : ce que tiennent les animaux s'écarte de cette ligne de vue. [top] : hauteur libre dans l'image (1 : le bord). */
    protected fun look(top: Float) { for (i in 0..2) sight.eye[i] = eye[i]; System.arraycopy(vp, 0, sight.vp, 0, 16); sight.top = top }

    // ------------------------------------------------------------------ caméra d'un diorama
    /** Part de l'écran que l'interface ne couvre pas (gauche, haut, droite, bas ; 0..1) : la scène s'y tient. */
    @Volatile var room = floatArrayOf(0f, 0f, 1f, 1f)
    private val open = floatArrayOf(0f, 0f, 1f, 1f); private var set = false
    var camD = 6f; private set
    /**
     * Tourne autour de [o] : [wide] mètres de large et [tall] de haut tiennent dans la place libre ([room]), au recul de [o] près.
     */
    protected fun diorama(o: Orbit, dt: Float, wide: Float, tall: Float, fov: Float = 30f) {
        val k = if (set) 1f - exp(-dt * 5f) else 1f; set = true; val r = room; for (i in 0..3) open[i] += (r[i] - open[i]) * k
        o.step(dt); val asp = viewW.toFloat() / max(1, viewH); val th = tan(Math.toRadians(fov / 2.0)).toFloat(); val fw = max(0.2f, open[2] - open[0]); val fh = max(0.2f, open[3] - open[1])
        val d = max(tall / (2f * th * fh), wide / (2f * th * asp * fw)) / o.zoomNow; camD = d
        val a = Math.toRadians(o.azNow.toDouble()).toFloat(); val e = Math.toRadians(o.elNow.toDouble()).toFloat()
        camera(o.at[0] + sin(a) * cos(e) * d, o.at[1] + sin(e) * d, o.at[2] + cos(a) * cos(e) * d, o.at[0], o.at[1], o.at[2], fov, max(0.25f, d * 0.08f), 90f, (open[1] + open[3]) - 1f, 1f - (open[0] + open[2]))
        look(1f - 2f * open[1] - 0.06f); synchronized(seen) { System.arraycopy(vp, 0, seen, 0, 16) }
    }
    private val seen = FloatArray(16)
    /** Où se voit ce point du monde, en parts d'écran (x, y vers le bas), depuis n'importe quel fil ; faux derrière l'œil. */
    fun where(x: Float, y: Float, z: Float, out: FloatArray): Boolean { val m = FloatArray(16); synchronized(seen) { System.arraycopy(seen, 0, m, 0, 16) }
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]; if (w < 0.05f) return false; out[0] = (m[0] * x + m[4] * y + m[8] * z + m[12]) / w * 0.5f + 0.5f; out[1] = 0.5f - (m[1] * x + m[5] * y + m[9] * z + m[13]) / w * 0.5f; return true }

    // ------------------------------------------------------------------ une vue dans la vue : portraits et loupe (depuis [inset])
    private val keep = FloatArray(16); private val lens = FloatArray(16); private val pv = FloatArray(16); private val pp = FloatArray(16); private val oldEye = FloatArray(3); private val alone = Beasts(); private val kept = FloatArray(16 + 9); private val backW = FloatArray(4)
    private fun card(vpNow: FloatArray, x: Float, y: Float, shape: Float, tone: FloatArray, lit: Float) { val p = extra[5]; p.use(); GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, vpNow, 0); GLES20.glUniform4f(p.u("uCard"), x, y, shape, lit); GLES20.glUniform3fv(p.u("uTone"), 1, tone, 0)
        GLES20.glDepthFunc(GLES20.GL_ALWAYS); GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE); fullTri(); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDepthFunc(GLES20.GL_LEQUAL); for (i in 0..3) GLES20.glEnableVertexAttribArray(i) }
    /**
     * Un portrait vivant : une vraie carte, avec son cadre et son fond, où l'animal respire et regarde. Rabattue ([Portrait.fold]), elle bascule en
     * arrière sur son bord du bas. Aucune zone de flou pendant ce temps (light.blurNear et blurFar à zéro).
     */
    protected fun portrait(c: Portrait, dt: Float) {
        val b = c.actor.beast; val hw = c.w; val hh = c.h; val cx = c.x * 2f - 1f; val cy = 1f - c.y * 2f; val an = c.fold.coerceIn(0f, 1f) * 1.30f; val ca = cos(an); val sa = sin(an); val k = 0.42f * sa
        // du cadre du portrait à l'écran : la carte pivote sur son bord du bas, en vraie perspective
        val m = lens; m.fill(0f); m[3] = 0f; m[7] = k; m[15] = 1f + k; m[0] = hw; m[4] = cx * k; m[12] = cx * (1f + k); m[5] = (cy - hh) * k + hh * ca; m[13] = (cy - hh) * (1f + k) + hh * ca; m[10] = 1f
        val asp = (hw * viewW) / (hh * viewH); val lit = (1f - 0.45f * sstep01(c.fold)) * c.light
        card(m, asp, 1f, if (c.oval) 1f else 0f, c.tone, lit); if (b == null) return
        System.arraycopy(vp, 0, keep, 0, 16); System.arraycopy(eye, 0, oldEye, 0, 3); val l = light; System.arraycopy(l.keyDir, 0, kept, 0, 3); System.arraycopy(l.keyCol, 0, kept, 3, 3); System.arraycopy(l.sky, 0, kept, 6, 3); System.arraycopy(l.ground, 0, kept, 9, 3); System.arraycopy(l.rim, 0, kept, 12, 3); kept[15] = l.expo; System.arraycopy(back, 0, backW, 0, 4)
        l.set(l.keyDir, -0.50f, 0.62f, 0.60f); l.set(l.keyCol, 2.9f * lit, 2.55f * lit, 2.05f * lit); l.set(l.sky, 0.50f * lit, 0.56f * lit, 0.64f * lit); l.set(l.ground, 0.34f * lit, 0.27f * lit, 0.21f * lit); l.set(l.rim, 1.5f * lit, 1.2f * lit, 0.9f * lit); l.expo = 0.66f; back[3] = 0f
        val a = c.actor; a.y = ALOFT; a.x = 0f; a.z = 0f; a.act(dt); alone.clear(); alone.layers = c.layers; alone.add(a.rig, b, null, 1f)
        // il tient dans le cadre du haut de sa coiffe jusqu'à l'écharpe ; les grands prennent un peu plus de recul
        val top = b.a.crown * a.rig.scaleOf(b); val half = max(top * 0.56f, 0.46f) / c.zoom; val ty = ALOFT + top * c.aim + 0.02f; val tx = c.aside * half; val d = 3.4f; val fov = Math.toDegrees(2.0 * kotlin.math.atan(half / d.toDouble())).toFloat()
        Matrix.perspectiveM(pp, 0, fov, asp, 1f, 9f); Matrix.setLookAtM(pv, 0, 0.30f + tx, ty + 0.12f, d, tx, ty, 0f, 0f, 1f, 0f); Matrix.multiplyMM(pp, 0, pp.copyOf(), 0, pv, 0); Matrix.multiplyMM(vp, 0, m, 0, pp, 0); eye[0] = 0.30f + tx; eye[1] = ty + 0.12f; eye[2] = d
        System.arraycopy(vp, 0, a.sight.vp, 0, 16); System.arraycopy(eye, 0, a.sight.eye, 0, 3)
        alone.draw(extra[1], extra[4], extra[2], gen, true) { lights(it, vp, eye[1]) }
        System.arraycopy(keep, 0, vp, 0, 16); System.arraycopy(oldEye, 0, eye, 0, 3); System.arraycopy(kept, 0, l.keyDir, 0, 3); System.arraycopy(kept, 3, l.keyCol, 0, 3); System.arraycopy(kept, 6, l.sky, 0, 3); System.arraycopy(kept, 9, l.ground, 0, 3); System.arraycopy(kept, 12, l.rim, 0, 3); l.expo = kept[15]; System.arraycopy(backW, 0, back, 0, 4)
    }
    private fun sstep01(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    /**
     * Une vraie loupe : la scène entière redessinée [power] fois plus grande dans un rond centré en (x, y) (parts d'écran), de rayon [r] (part de
     * la hauteur) ; puis sa monture [frame], un maillage dont le verre a pour rayon 1 autour de l'origine, face à +z.
     */
    protected fun magnify(x: Float, y: Float, r: Float, power: Float, frame: SMesh?, tilt: Float = 0f) {
        if (r < 0.004f) return; val asp = viewW.toFloat() / max(1, viewH); val cx = x * 2f - 1f; val cy = 1f - y * 2f; val ry = r * 2f; val rx = ry / asp
        System.arraycopy(vp, 0, keep, 0, 16); val m = lens
        Matrix.setIdentityM(m, 0); m[0] = rx; m[5] = ry; m[12] = cx; m[13] = cy; card(m, 1f, 1f, 2f, NIGHT, 1f)
        Matrix.setIdentityM(m, 0); m[0] = power; m[5] = power; m[12] = cx * (1f - power); m[13] = cy * (1f - power); Matrix.multiplyMM(vp, 0, m, 0, keep, 0)
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST); val px = ((cx - rx) * 0.5f + 0.5f) * bw; val py = ((cy - ry) * 0.5f + 0.5f) * bh; GLES20.glScissor(max(0, px.toInt()), max(0, py.toInt()), (rx * bw).toInt() + 2, (ry * bh).toInt() + 2)
        magnified = true; anew(); magnified = false; GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        if (frame != null) { // la monture : le même soleil, une petite perspective à elle
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT); System.arraycopy(eye, 0, oldEye, 0, 3); System.arraycopy(light.keyDir, 0, kept, 0, 3); light.set(light.keyDir, -0.45f, 0.70f, 0.55f); val far = light.fogK; light.fogK = 0f; val w = back[3]; back[3] = 0f
            Matrix.setIdentityM(m, 0); m[0] = rx; m[5] = ry; m[10] = -0.05f; m[12] = cx; m[13] = cy; System.arraycopy(m, 0, vp, 0, 16); eye[0] = 0f; eye[1] = 0f; eye[2] = 8f
            Matrix.setIdentityM(pv, 0); Matrix.rotateM(pv, 0, tilt, 0f, 0f, 1f); stamp(frame, pv)
            System.arraycopy(oldEye, 0, eye, 0, 3); System.arraycopy(kept, 0, light.keyDir, 0, 3); light.fogK = far; back[3] = w }
        System.arraycopy(keep, 0, vp, 0, 16)
    }
    /** Vrai pendant que la loupe redessine la scène (pour montrer ce que l'œil nu ne voit pas). */
    protected var magnified = false; private set

    // ================================================================== particules
    internal class Part { var kind = 0; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var span = 1f; var s = 0f; var r = 1f; var g = 1f; var b = 1f; var rot = 0f; var spin = 0f; var fall = 0f; var drag = 0f; var grow = 0f; var floor = true }
    private lateinit var starM: SMesh; private lateinit var heartM: SMesh; private lateinit var noteM: SMesh; private lateinit var zedM: SMesh; private lateinit var ballM: SMesh
    private val m = FloatArray(16); protected val rnd = Random(77)
    private val parts = Array(190) { Part() }; private var nextP = 0
    protected fun sweep() { for (p in parts) p.life = 0f }
    fun part(kind: Int, x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float, fall: Float = 0f, drag: Float = 0f, r: Float = 1f, g: Float = 1f, b: Float = 1f): Part {
        val p = parts[nextP]; nextP = (nextP + 1) % parts.size; p.kind = kind; p.x = x; p.y = y; p.z = z; p.s = s; p.vx = vx; p.vy = vy; p.vz = vz; p.life = span; p.span = span; p.fall = fall; p.drag = drag; p.r = r; p.g = g; p.b = b; p.rot = rnd.nextFloat() * TAU; p.spin = (rnd.nextFloat() - 0.5f) * 9f; p.grow = 0f; p.floor = true; return p
    }
    fun rf(a: Float, b: Float) = a + (b - a) * rnd.nextFloat()
    fun puffs(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = i * TAU / n + rnd.nextFloat(); part(PUFF, x + cos(a) * 0.12f, y + 0.05f, z + sin(a) * 0.12f, rf(0.10f, 0.17f), cos(a) * v * rf(0.6f, 1.1f), rf(0.1f, 0.5f), sin(a) * v * 0.7f, rf(0.4f, 0.7f), 0f, 4f, 0.74f, 0.58f, 0.42f).grow = 0.35f } }
    fun star(x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(STAR, x, y, z, s, vx, vy, vz, span, 7f, 0.6f) }
    fun stars(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = (i + rnd.nextFloat()) * TAU / n; star(x, y, z, rf(0.055f, 0.10f), cos(a) * v, 1.2f + rnd.nextFloat() * v, sin(a) * v * 0.5f + 0.3f, rf(0.6f, 1f)) } }
    fun hearts(x: Float, y: Float, z: Float, n: Int) { for (i in 0 until n) part(HEART, x + rf(-0.35f, 0.35f), y, z + rf(-0.1f, 0.3f), rf(0.06f, 0.12f), rf(-0.4f, 0.4f), rf(0.7f, 1.5f), 0.1f, rf(0.9f, 1.5f), 0f, 0.5f) }
    fun glow(x: Float, y: Float, z: Float, s: Float, r: Float, g: Float, b: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(GLOW, x, y, z, s, vx, vy, vz, span, 0f, 0f, r, g, b).floor = false }
    /** Une feuille d'automne qui tombe du ciel, pour la fête. */
    protected fun confetti() { val c = FLAGS[rnd.nextInt(5)]; part(PAPER, rf(-1.7f, 1.7f), 3.3f, rf(-1.4f, 1.2f), rf(0.055f, 0.095f), rf(-0.3f, 0.3f), -0.5f, 0f, 3.2f, 0.9f, 1.4f, c[0], c[1], c[2]) }

    /** Fait avancer les poussières et pose celles qui ont un volume ; les autres se dessinent dans [motes]. */
    protected fun dusts(d: Float) {
        for (p in parts) { if (p.life <= 0f) continue
            p.life -= d; if (p.life <= 0f) continue
            val q = exp(-p.drag * d); p.vx *= q; p.vz *= q; p.vy = p.vy * q - p.fall * d; p.x += p.vx * d; p.y += p.vy * d; p.z += p.vz * d; p.rot += p.spin * d
            if (p.floor && p.y < p.s * 0.6f && p.vy < 0f && p.x * p.x + p.z * p.z < 7f) { p.y = p.s * 0.6f; p.vy *= -0.55f; p.vx *= 0.7f; p.vz *= 0.7f; if (p.kind == PAPER) { p.vy = 0f; p.spin = 0f } }
            val mesh = when (p.kind) { STAR -> starM; HEART -> heartM; NOTE -> noteM; ZED -> zedM; FOAM -> ballM; else -> null } ?: continue
            val k = min(1f, p.life / p.span * 4f) * min(1f, (p.span - p.life) * 14f); val s = p.s * k
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p.x, p.y, p.z)
            if (p.kind == STAR) { Matrix.rotateM(m, 0, p.rot * 57f, 0f, 1f, 0f); Matrix.rotateM(m, 0, p.rot * 20f, 0f, 0f, 1f) } else Matrix.rotateM(m, 0, 14f * sin(p.rot), 0f, 0f, 1f)
            Matrix.scaleM(m, 0, s, s, s); val it = put(mesh, m, 0.4f, p.kind == FOAM, false); it.tint[0] = p.r; it.tint[1] = p.g; it.tint[2] = p.b }
    }
    /** Depuis [glow] : fumées, lueurs, feuilles. La scène ajoute ses propres sprites, puis appelle drawFx. */
    protected fun motes() {
        for (p in parts) { if (p.life <= 0f) continue; val u = p.life / p.span
            when (p.kind) {
                PUFF -> sprite(p.x, p.y, p.z, p.s * (1f + p.grow * (1f - u) * 4f), p.r, p.g, p.b, 0.42f * u, 1f)
                GLOW -> sprite(p.x, p.y, p.z, p.s, p.r, p.g, p.b, min(1f, u * 2f), 2f)
                PAPER, PETAL -> { val c = cos(p.rot); val n = sin(p.rot); val f = cos(p.rot * 1.7f); val s = p.s * min(1f, u * 6f); solid.quad(p.x, p.y, p.z, c * s, n * s * 0.4f, n * s, -n * s * f * 0.7f, c * s * 0.6f, s * f * 0.7f, -n * 0.4f, 0.8f, 0.4f, 0f, 0f, 1f, 1f, p.r, p.g, p.b, 1f, 5f) } } }
    }
    override fun glow() { motes(); drawFx() }
    /** Petite étoile qui tourne autour d'une tête étourdie. */
    fun halo(x: Float, y: Float, z: Float, s: Float, a: Float) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z); Matrix.rotateM(m, 0, a * 80f, 0f, 1f, 0f); Matrix.scaleM(m, 0, s, s, s); put(starM, m, 0.4f, false, false) }
    fun time() = clock

    companion object {
        const val PUFF = 1; const val STAR = 2; const val HEART = 3; const val NOTE = 4; const val PAPER = 5; const val PETAL = 6; const val GLOW = 7; const val FOAM = 8; const val ZED = 9
        /** Les feuilles d'automne qui pleuvent sur le vainqueur. */
        val FLAGS = listOf(rgb(0xD9862C), rgb(0xE8B23C), rgb(0xB4512A), rgb(0x9AA83C), rgb(0xC96A2E))
        /** Les portraits se font très haut : au-dessus de tout ce qui porte ombre. */
        private const val ALOFT = 60f
        private val NIGHT = floatArrayOf(0f, 0f, 0f)
    }
}

/** Regard autour d'un diorama : on demande ([az], [el], [zoom], [aim]), la caméra suit en douceur. Angles en degrés, 0 de face. */
internal class Orbit(private val side: Float = 32f, private val low: Float = 4f, private val high: Float = 34f, private val near: Float = 2.4f) {
    @Volatile var az = 0f; @Volatile var el = 12f; @Volatile var zoom = 1f; @Volatile var pace = 4f
    @Volatile private var goal = floatArrayOf(0f, 0.9f, 0f); val at = floatArrayOf(0f, 0.9f, 0f)
    var azNow = 0f; private set; var elNow = 12f; private set; var zoomNow = 1f; private set
    /** Le doigt a glissé de (dx, dy), en parts d'écran. */
    fun drag(dx: Float, dy: Float) { az = (az - dx * 70f).coerceIn(-side, side); el = (el + dy * 45f).coerceIn(low, high) }
    fun pinch(k: Float) { zoom = (zoom * k).coerceIn(1f, near) }
    /** Ce que l'on regarde. */
    fun aim(x: Float, y: Float, z: Float) { goal = floatArrayOf(x, y, z) }
    fun pose(az: Float, el: Float, zoom: Float = 1f) { this.az = az; this.el = el; this.zoom = zoom }
    /** Sans transition. */
    fun jump() { azNow = az; elNow = el; zoomNow = zoom; goal.copyInto(at) }
    internal fun step(dt: Float) { val k = 1f - exp(-dt * pace); azNow += (az - azNow) * k; elNow += (el - elNow) * k; zoomNow += (zoom - zoomNow) * k; val g = goal; for (i in 0..2) at[i] += (g[i] - at[i]) * k }
}

/** Un portrait à dessiner avec [ForestScene.portrait] : centre (x, y) et taille (w, h) en parts d'écran, y vers le bas. */
internal class Portrait(val actor: Actor) {
    var x = 0.5f; var y = 0.5f; var w = 0.1f; var h = 0.1f
    /** 0 debout, 1 rabattu. */
    var fold = 0f
    var oval = false; var zoom = 1f; var light = 1f
    /** Ce que regarde l'objectif : la hauteur (part de la taille de l'animal) et le côté (vers la main qui tient quelque chose, si positif). */
    var aim = 0.86f; var aside = 0f
    /** Couches de poils : un petit portrait n'en montre pas plus. */
    var layers = 7
    /** Couleur du fond, derrière l'animal. */
    var tone = floatArrayOf(0.40f, 0.47f, 0.42f)
}
