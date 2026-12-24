package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.goodbrainrot.app.audio.GameMusic
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

// ===========================================================================
// Vroum Vrouuuuuuum — GÉNÉRIQUE (≈ 15 s) puis fond vivant de l'écran titre et du menu des modes.
// Moteur à part du jeu : un VRAI circuit en 3D (tracé à virages en coordonnées monde, caméra libre avec roulis),
// les bolides du jeu en sprites (dos `vr_*` / face `vf_*` choisis selon l'angle de vue, peinture du joueur),
// le décor du circuit Forêt au coucher de soleil, particules (fumée de dérapage, étincelles, poussière,
// flammes de boost), reflet du soleil et lens flare, ralenti (rampe de vitesse) et secousses.
// Le temps du générique est calé sur la position de lecture de sa bande-son (vv_intro.ogg, montée hors-ligne) :
// chaque plan, impact et passage tombe sur le son, même si le décodage de la piste a pris du retard.
// Les sprites sont tournés vers la caméra (billboards) et triés du plus loin au plus proche ; le sol est plat,
// sans tampon de profondeur : pas de scintillement des marquages, même vus au ras du bitume.
// ===========================================================================

/** Montage du générique : début de chaque plan (secondes), ralenti, coup du logo, fin. */
internal object VCine {
    const val S2 = 3.0f          // travelling au ras du bitume
    const val S3 = 5.0f          // dérapage dans l'épingle
    const val S4 = 7.4f          // tremplin : approche
    const val TAKEOFF = 7.95f    //   décollage (ralenti juste après)
    const val S4C = 9.25f        //   contrechamp : il retombe vers nous
    const val S5 = 10.1f         // boost
    const val BOOST = 10.35f
    const val S6 = 11.6f         // grue au-dessus du peloton
    const val S7 = 13.0f         // le bolide du joueur fonce vers la caméra
    const val SLAM = 13.55f      // le logo claque
    const val END = 15.0f        // écran titre
    /** passages devant la caméra du premier plan (la musique « tombe » sur le premier) */
    val PASS = floatArrayOf(1.6f, 1.74f, 1.9f, 2.02f, 2.2f, 2.36f, 2.58f)
    val PASS_LAT = floatArrayOf(-2.35f, 2.15f, -4.7f, 4.6f, -2.0f, 2.3f, -4.4f)

    /** Vitesse du temps du monde : ralenti au décollage, retour au temps réel juste avant le sommet du saut. */
    fun timeScale(t: Float): Float = when {
        t < TAKEOFF -> 1f
        t < TAKEOFF + 0.15f -> lerp(1f, 0.12f, smooth((t - TAKEOFF) / 0.15f))
        t < 8.95f -> 0.12f
        t < S4C -> lerp(0.12f, 1f, smooth((t - 8.95f) / (S4C - 8.95f)))
        else -> 1f
    }
    private const val STEP = 0.004f
    private val wTab = FloatArray((17f / STEP).toInt() + 2).also { a -> for (i in 1 until a.size) a[i] = a[i - 1] + timeScale((i - 0.5f) * STEP) * STEP }
    /** temps du monde au temps [t] du générique */
    fun world(t: Float): Float {
        if (t <= 0f) return t
        val f = t / STEP; val i = f.toInt()
        if (i >= wTab.size - 1) return wTab.last() + (t - (wTab.size - 1) * STEP)
        return wTab[i] + (wTab[i + 1] - wTab[i]) * (f - i)
    }
    val W_TAKEOFF = world(TAKEOFF)
    const val JUMP_W = 0.75f            // durée du saut en temps du monde
    const val JUMP_H = 6.6f
    /** instant (temps du générique) de l'atterrissage */
    val LAND: Float = run { var t = TAKEOFF; while (world(t) < W_TAKEOFF + JUMP_W) t += 0.002f; t }

    fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
}

internal class VroumCineView(ctx: Context, hero: Int, heroHue: Float, musicRes: Int) : PacedGlView(ctx) {
    val renderer = VroumCineRenderer(ctx, hero, heroHue, musicRes)
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

private class CTex(val id: Int, val uMax: Float, val vMax: Float, val aspect: Float)

internal class VroumCineRenderer(private val ctx: Context, private val hero: Int, private val heroHue: Float, private val musicRes: Int) : GLSurfaceView.Renderer {
    /** temps du générique (s) publié pour le calque Compose (bandes, flash, logo) */
    @Volatile var time = 0f; private set
    /** 0..1 : intensité des lignes de vitesse du calque Compose */
    @Volatile var speedFx = 0f; private set
    /** générique terminé ou passé : fond « ambiance » de l'écran titre et des menus */
    @Volatile var ambient = false
    /** le générique ne démarre qu'à cet ordre (le calque est prêt) */
    @Volatile var started = false

    private val theme = THEMES[0]          // Forêt au coucher de soleil : le circuit signature (soleil rayé, sapins)

    // ------------------------------------------------------------------ tracé du circuit (coordonnées monde, 1 m)
    private val S_MIN = -400; private val S_MAX = 4200
    private val n = S_MAX - S_MIN + 1
    private val px = FloatArray(n); private val pz = FloatArray(n); private val ph = FloatArray(n)
    private val ROAD = 7.3f                // demi-largeur : 4 voies de 3,2 m + bas-côté
    private val PAD_S = 700f

    private fun headingDeg(s: Float): Float {
        fun ramp(a: Float, b: Float, v0: Float, v1: Float) = VCine.lerp(v0, v1, VCine.smooth((s - a) / (b - a)))
        return when {
            s < 420f -> 0f
            s < 480f -> ramp(420f, 480f, 0f, 72f)     // l'épingle
            s < 520f -> 72f
            s < 610f -> ramp(520f, 610f, 72f, 0f)
            s < 1030f -> 0f
            s < 1090f -> ramp(1030f, 1090f, 0f, -24f)  // le S vu de la grue
            s < 1160f -> ramp(1090f, 1160f, -24f, 18f)
            s < 1220f -> ramp(1160f, 1220f, 18f, 0f)
            else -> 4f * sin((s - 1220f) / 420f)
        }
    }
    init {
        val i0 = -S_MIN
        px[i0] = 0f; pz[i0] = 0f; ph[i0] = 0f
        for (i in i0 + 1 until n) { val a = Math.toRadians(headingDeg((i + S_MIN - 0.5f)).toDouble()); px[i] = px[i - 1] + sin(a).toFloat(); pz[i] = pz[i - 1] + cos(a).toFloat(); ph[i] = a.toFloat() }
        for (i in i0 - 1 downTo 0) { px[i] = px[i + 1]; pz[i] = pz[i + 1] - 1f; ph[i] = 0f }
    }
    // point du tracé : abscisse [s], décalage latéral [lat] (+ = à droite du sens de course, vers +x à cap nul), hauteur [h]
    private val pt = FloatArray(3)
    private fun at(s: Float, lat: Float, h: Float = 0f, out: FloatArray = pt): FloatArray {
        val f = (s - S_MIN).coerceIn(0f, n - 1.001f); val i = f.toInt(); val k = f - i
        val x = px[i] + (px[i + 1] - px[i]) * k; val z = pz[i] + (pz[i + 1] - pz[i]) * k; val a = ph[i] + (ph[i + 1] - ph[i]) * k
        out[0] = x + cos(a) * lat; out[1] = h; out[2] = z - sin(a) * lat
        return out
    }
    private fun headAt(s: Float): Float { val f = (s - S_MIN).coerceIn(0f, n - 1.001f); val i = f.toInt(); return ph[i] + (ph[i + 1] - ph[i]) * (f - i) }

    // ------------------------------------------------------------------ décor (posé une fois, trié par abscisse)
    private class Dec(val s: Float, val x: Float, val z: Float, val tex: String, val w: Float, val shade: Float)
    private val decor = ArrayList<Dec>()
    private fun buildDecor() {
        val rnd = Random(7)
        val kinds = listOf("vr_tree1" to 2.6f, "vr_tree2" to 2.9f, "vr_tree3" to 2.5f, "vr_tree1" to 2.7f, "vr_tree2" to 3.1f, "vr_bush" to 1.1f, "vr_rock" to 1.0f, "vr_tree3" to 2.4f)
        var s = -300f
        while (s < S_MAX - 50) {
            for (side in intArrayOf(-1, 1)) {
                val near = rnd.nextFloat() < 0.55f
                val lat = side * (ROAD + (if (near) 2.2f + rnd.nextFloat() * 5f else 8f + rnd.nextFloat() * 26f))
                val k = kinds[rnd.nextInt(kinds.size)]
                val ss = s + rnd.nextFloat() * 6f
                val p = at(ss, lat)
                if (clearOfRoad(p[0], p[2], ss, k.second * 3.2f * 0.35f + 1.2f))
                    decor.add(Dec(ss, p[0], p[2], k.first, k.second * 3.2f * (0.85f + rnd.nextFloat() * 0.3f), 0.82f + rnd.nextFloat() * 0.18f))
            }
            s += 5.5f + rnd.nextFloat() * 4f
        }
        // tribunes et public au premier plan, lampadaires et drapeaux le long des lignes droites
        for (ss in floatArrayOf(150f)) for (side in intArrayOf(-1, 1)) { val p = at(ss + side * 8f, side * (ROAD + 7.5f)); decor.add(Dec(ss, p[0], p[2], "vv_fin_stand", 11f, 1f)) }
        var f = 300f
        while (f < 1500f) { for (side in intArrayOf(-1, 1)) { val p = at(f, side * (ROAD + 1.4f)); if (clearOfRoad(p[0], p[2], f, 0.9f)) decor.add(Dec(f, p[0], p[2], if ((f / 46f).toInt() % 3 == 0) "vv_flag" else "vr_lamp", if ((f / 46f).toInt() % 3 == 0) 2.4f else 2.4f * 3.2f * 0.5f, 1f)) }; f += 46f }
        for (i in 0 until 26) { val ss = 1290f + i * 2.7f; val side = if (i % 2 == 0) -1 else 1; val p = at(ss, side * (ROAD + 1.0f + (i % 3) * 0.9f)); decor.add(Dec(ss, p[0], p[2], "vv_" + CHEER_KEYS[i % CHEER_KEYS.size], 1.7f, 1f)) }
        decor.sortBy { it.s }
    }
    /** vrai si (x, z) est à au moins [m] mètres du bitume (le tracé revient sur lui-même dans l'épingle) */
    private fun clearOfRoad(x: Float, z: Float, s: Float, m: Float): Boolean {
        var i = (s - 260f - S_MIN).toInt().coerceAtLeast(0)
        val e = (s + 260f - S_MIN).toInt().coerceAtMost(n - 1)
        while (i <= e) { val dx = px[i] - x; val dz = pz[i] - z; if (dx * dx + dz * dz < (ROAD + m) * (ROAD + m)) return false; i += 2 }
        return true
    }

    // ------------------------------------------------------------------ bolides
    private val heroKey = VEHICLES[hero.coerceIn(0, VEHICLES.size - 1)].key
    /** le peloton : sept concurrents variés (pas la fusée : sa vue de face a un visage) */
    private val pack: List<Int> = run {
        val pref = listOf("car", "monster", "moto", "firetruck", "dragon", "tractor", "trex", "bear", "excavator", "lion", "tank")
        pref.filter { it != heroKey }.take(7).map { k -> VEHICLES.indexOfFirst { it.key == k } }
    }
    private fun widthOf(v: Int): Float = when (VEHICLES[v].key) { "moto" -> 1.75f; "dragon" -> 2.9f; "monster", "firetruck", "tank", "excavator" -> 2.6f; "trex" -> 2.5f; else -> 2.3f }

    private class Car(var v: Int, var s: Float, var lat: Float, var h: Float = 0f, var roll: Float = 0f, var slide: Float = 0f,
                      var boost: Float = 0f, var blur: Float = 0f, var hero: Boolean = false)
    private val cars = ArrayList<Car>(10)
    private val carPool = Array(10) { Car(0, 0f, 0f) }
    private fun car(v: Int, s: Float, lat: Float, isHero: Boolean = false): Car {
        val c = carPool[cars.size]; c.v = v; c.s = s; c.lat = lat; c.h = 0f; c.roll = 0f; c.slide = 0f; c.boost = 0f; c.blur = 0f; c.hero = isHero
        cars.add(c); return c
    }

    // ------------------------------------------------------------------ particules (temps du monde)
    private class P(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, var life: Float, val max: Float,
                    val r: Float, val g: Float, val b: Float, val a: Float, val s0: Float, val s1: Float, val add: Boolean, val grav: Float, val drag: Float)
    private val parts = ArrayList<P>(600)
    private fun spawn(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, r: Float, g: Float, b: Float, a: Float, s0: Float, s1: Float, add: Boolean = false, grav: Float = 0f, drag: Float = 0f) {
        if (parts.size < 600) parts.add(P(x, y, z, vx, vy, vz, life, life, r, g, b, a, s0, s1, add, grav, drag))
    }

    // ------------------------------------------------------------------ caméra du plan courant
    private val eye = FloatArray(3); private val look = FloatArray(3)
    private var roll = 0f; private var fovL = 50f
    private var shake = 0f
    private val sunDir = floatArrayOf(0f, 0.06f, 1f)
    private var lastShot = -1
    private var shotT = 0f

    // ------------------------------------------------------------------ GL
    private var program = 0
    private var aPos = 0; private var aUV = 0; private var aCol = 0
    private var uMVP = 0; private var uTex = 0; private var uFog = 0; private var uFogColor = 0; private var uEye = 0; private var uFogA = 0; private var uFogB = 0; private var uAdd = 0
    private var white = 0
    private var disc: CTex? = null; private var ring: CTex? = null
    private val tex = HashMap<String, CTex>()
    private val proj = FloatArray(16); private val viewN = FloatArray(16); private val view = FloatArray(16); private val rz = FloatArray(16)
    private val mvp = FloatArray(16); private val mvpN = FloatArray(16); private val skyM = FloatArray(16)
    private var aspect = 1f; private var vw = 1; private var vh = 1
    private var lastNs = 0L
    private var t0Ns = 0L
    private var synced = false
    /** vrai dès la première image dessinée (textures chargées) : le générique et sa musique peuvent partir */
    @Volatile var ready = false
    private var ambT = 0f
    private val MAX_V = 24000
    private val va = FloatArray(MAX_V * 9)
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(MAX_V * 9 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var nv = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = buildProgram()
        aPos = GLES20.glGetAttribLocation(program, "aPos"); aUV = GLES20.glGetAttribLocation(program, "aUV"); aCol = GLES20.glGetAttribLocation(program, "aCol")
        uMVP = GLES20.glGetUniformLocation(program, "uMVP"); uTex = GLES20.glGetUniformLocation(program, "uTex")
        uFog = GLES20.glGetUniformLocation(program, "uFog"); uFogColor = GLES20.glGetUniformLocation(program, "uFogColor"); uEye = GLES20.glGetUniformLocation(program, "uEye")
        uFogA = GLES20.glGetUniformLocation(program, "uFogA"); uFogB = GLES20.glGetUniformLocation(program, "uFogB"); uAdd = GLES20.glGetUniformLocation(program, "uAdd")
        white = makeWhite(); disc = CTex(makeDisc(), 1f, 1f, 1f); ring = CTex(makeRing(), 1f, 1f, 1f)
        tex.clear()
        if (decor.isEmpty()) buildDecor()
        val names = HashSet<String>()
        for (d in decor) names.add(d.tex)
        for (v in pack + hero) { names.add("vr_" + VEHICLES[v].key); names.add("vf_" + VEHICLES[v].key) }
        names.add(vroumSpringTex(theme))
        for (nm in names) loadTexture(nm)?.let { tex[nm] = it }
        if (heroHue != 0f) { loadTexture("vr_$heroKey", heroHue)?.let { tex["hero_r"] = it }; loadTexture("vf_$heroKey", heroHue)?.let { tex["hero_f"] = it } }
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)      // textures pré-multipliées (comme le jeu)
        GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        lastNs = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height); vw = width; vh = height; aspect = width.toFloat() / max(1, height)
    }

    // ================================================================== image
    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.05f)
        lastNs = now
        // horloge : la bande-son fait foi ; sans elle (son coupé, piste pas prête après 1 s) l'horloge murale prend le relais
        var t = time
        if (!ambient && started) {
            if (t0Ns == 0L) t0Ns = now
            val m = GameMusic.positionOf(musicRes)
            if (m > 0.02f && m < VCine.END + 1.5f) { synced = true; t += dt; t = if (abs(m - t) > 0.15f) m else t + (m - t) * 0.2f }
            else if (synced || com.goodbrainrot.app.audio.SoundEngine.appPaused || now - t0Ns > 3_000_000_000L) t += dt   // musique en retard : on attend (au noir) jusqu'à 3 s (pas si le son est coupé)
            if (t >= VCine.END) ambient = true
        }
        if (ambient) ambT += dt
        val wdt = if (ambient) dt else dt * VCine.timeScale(t)
        time = t

        cars.clear()
        if (ambient) layoutAmbient(ambT) else layout(t)
        stepParticles(wdt)

        // ---------- matrices
        val portrait = aspect < 1f
        val fovV = if (portrait) min(88f, fovL * 1.45f) else fovL
        Matrix.perspectiveM(proj, 0, fovV, aspect, 0.25f, 1800f)
        val shk = shake
        val sx = if (shk > 0f) (Random.nextFloat() - 0.5f) * shk else 0f
        val sy = if (shk > 0f) (Random.nextFloat() - 0.5f) * shk else 0f
        Matrix.setLookAtM(viewN, 0, eye[0] + sx, eye[1] + sy, eye[2], look[0] + sx * 3f, look[1] + sy * 3f, look[2], 0f, 1f, 0f)
        Matrix.setRotateM(rz, 0, roll, 0f, 0f, 1f)
        Matrix.multiplyMM(view, 0, rz, 0, viewN, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        Matrix.multiplyMM(mvpN, 0, proj, 0, viewN, 0)
        // ciel : rotation 2D du roulis, corrigée de l'allongement de l'écran
        Matrix.setIdentityM(skyM, 0)
        val cr = cos(Math.toRadians(roll.toDouble())).toFloat(); val sr = sin(Math.toRadians(roll.toDouble())).toFloat()
        skyM[0] = cr; skyM[1] = sr * aspect; skyM[4] = -sr / aspect; skyM[5] = cr

        val fogC = theme.fog
        GLES20.glClearColor(theme.sky[3].r, theme.sky[3].g, theme.sky[3].b, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aUV); GLES20.glEnableVertexAttribArray(aCol)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glUniform1i(uTex, 0)
        GLES20.glUniform3f(uFogColor, fogC.r, fogC.g, fogC.b)
        GLES20.glUniform1f(uFogA, 140f); GLES20.glUniform1f(uFogB, 560f)
        GLES20.glUniform3f(uEye, eye[0], eye[1], eye[2])
        GLES20.glUniform1f(uAdd, 0f)

        GLES20.glUniformMatrix4fv(uMVP, 1, false, skyM, 0); GLES20.glUniform1f(uFog, 0f)
        val sun = drawSky(fovV)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0); GLES20.glUniform1f(uFog, 1f)
        drawGround()
        drawSprites()
        GLES20.glUniformMatrix4fv(uMVP, 1, false, skyM, 0); GLES20.glUniform1f(uFog, 0f)
        drawFlare(sun)
        shake *= exp(-dt * 7f)
        ready = true
    }

    // ================================================================== montage
    private fun setCam(s: Float, lat: Float, h: Float, ls: Float, llat: Float, lh: Float) {
        at(s, lat, h, eye); at(ls, llat, lh, look)
    }
    private fun sunAt(az: Float, el: Float) { val a = Math.toRadians(az.toDouble()); val e = Math.toRadians(el.toDouble()); sunDir[0] = (sin(a) * cos(e)).toFloat(); sunDir[1] = sin(e).toFloat(); sunDir[2] = (cos(a) * cos(e)).toFloat() }
    private fun kick(k: Float) { shake = max(shake, k) }

    private fun layout(t: Float) {
        val shot = when { t < VCine.S2 -> 0; t < VCine.S3 -> 1; t < VCine.S4 -> 2; t < VCine.S4C -> 3; t < VCine.S5 -> 4; t < VCine.S6 -> 5; t < VCine.S7 -> 6; else -> 7 }
        if (shot != lastShot) { lastShot = shot; parts.clear(); shotT = t }
        roll = 0f; speedFx = 0f
        when (shot) {
            // 1 — ROUTE VIDE face au soleil, au ras du sol ; le peloton surgit de derrière la caméra et la frôle
            0 -> {
                sunAt(-4f, 4.2f)
                val sc = 60f + 3.5f * t
                setCam(sc, -0.15f, 0.55f + 0.04f * t, sc + 220f, -1.5f, 7.5f - 0.6f * t)
                fovL = 46f
                if (t > 1.0f && t < VCine.PASS[0]) shake = max(shake, 0.02f + 0.06f * (t - 1f))
                for (k in VCine.PASS.indices) {
                    val dtp = t - VCine.PASS[k]
                    if (dtp < -0.35f) continue
                    val c = car(pack[k % pack.size], sc + 0.8f + 46f * dtp, VCine.PASS_LAT[k])
                    c.blur = (1f - dtp * 1.2f).coerceIn(0f, 1f)
                    if (dtp > 0f && dtp < 0.05f) kick(0.16f)
                    if (dtp > -0.05f && dtp < 0.6f) dust(c, 0.6f)
                }
                speedFx = if (t > VCine.PASS[0]) 0.55f * (1f - ((t - 2.6f) / 0.4f).coerceIn(0f, 1f)) else 0f
            }
            // 2 — TRAVELLING au ras du bitume entre deux bolides ; celui du joueur double en frôlant la caméra
            1 -> {
                sunAt(6f, 5f)
                val u = t - VCine.S2
                val sc = 330f + 41f * u
                setCam(sc, -1.25f, 0.42f, sc + 34f, -0.5f, 0.95f)
                roll = 2.2f * sin(u * 2.3f); fovL = 52f
                car(pack[1], sc + 4.2f + 0.9f * u, -3.75f)
                car(pack[0], sc + 9.5f - 0.6f * u, 2.7f)
                val hc = car(hero, sc - 6f + 12.5f * u, 0.35f, true); hc.blur = (1f - abs(hc.s - sc) / 6f).coerceIn(0f, 1f) * 0.8f
                if (abs(hc.s - sc) < 0.6f) kick(0.10f)
                car(pack[2], sc + 26f + 1.5f * u, -1.6f); car(pack[3], sc + 37f + 0.5f * u, 4.8f); car(pack[4], sc + 52f, -4.8f)
                speedFx = 0.45f
            }
            // 3 — DÉRAPAGE dans l'épingle : la caméra suit, penchée ; fumée des pneus qui roule vers nous, étincelles
            2 -> {
                sunAt(70f, 5f)
                val u = t - VCine.S3
                val s = 398f + 37f * u
                val d = VCine.smooth((u - 0.45f) / 0.55f) * (1f - VCine.smooth((u - 1.85f) / 0.5f))
                val lat = 1.2f - 3.9f * d
                val c = car(hero, s, lat, true)
                c.roll = 6.5f * d; c.slide = d
                setCam(s - 9.5f, lat + 1.2f + 1.6f * d, 1.9f, s + 2.5f, lat - 0.4f * d, 0.55f)
                roll = -7f * d; fovL = 50f
                val r1 = car(pack[5], s + 19f - 1.2f * u, 3.0f - 2.4f * d); r1.roll = 4f * d; r1.slide = d * 0.7f
                car(pack[6], s - 15f + 0.8f * u, 3.2f)
                if (d > 0.15f) { tireSmoke(c, d); tireSmoke(r1, d * 0.6f); if (Random.nextFloat() < d * 0.8f) sparks(c) }
                speedFx = 0.25f
            }
            // 4 — TREMPLIN : approche derrière lui, il s'envole au ralenti devant le soleil
            3 -> {
                val w = VCine.world(t); val wt = VCine.W_TAKEOFF
                val s = PAD_S + 40f * (w - wt)
                val air = ((w - wt) / VCine.JUMP_W).coerceIn(0f, 1f)
                val lift = if (w > wt) 4f * VCine.JUMP_H * air * (1f - air) else 0f
                val c = car(hero, s, 0f, true); c.h = lift; c.roll = if (w > wt) -10f * sin(air * 6.28f) * 0.4f else 0f
                // de la poursuite au plan au ras du tremplin, qui lève les yeux vers lui
                val k = VCine.smooth((t - (VCine.TAKEOFF - 0.12f)) / 0.45f)
                val chaseS = min(s, PAD_S + 1f) - 7.5f
                val lowS = PAD_S - 12.5f + 2.5f * (t - VCine.TAKEOFF).coerceAtLeast(0f)
                at(VCine.lerp(chaseS, lowS, k), VCine.lerp(1.5f, -2.4f, k), VCine.lerp(1.0f, 0.45f, k), eye)
                at(VCine.lerp(s + 24f, s, k), VCine.lerp(0f, 0f, k), VCine.lerp(1.8f, lift + 1.1f, k), look)
                fovL = VCine.lerp(50f, 42f, k)
                // le soleil est placé là où le bolide passera au sommet : silhouette sur le disque
                run { val apexS = PAD_S + 40f * VCine.JUMP_W * 0.42f; val ap = at(apexS, 0f, VCine.JUMP_H * 0.97f + 1.0f, FloatArray(3))
                    val ex = at(PAD_S - 12.5f + 2.5f * 0.6f, -2.4f, 0.45f, FloatArray(3))
                    val dx = ap[0] - ex[0]; val dy = ap[1] - ex[1]; val dz = ap[2] - ex[2]; val l = sqrt(dx * dx + dy * dy + dz * dz)
                    sunDir[0] = dx / l; sunDir[1] = dy / l; sunDir[2] = dz / l }
                if (w > wt && w - wt < 0.03f) { kick(0.25f); padBurst() }
                if (w > wt + 0.05f && Random.nextFloat() < 0.7f) { val p = at(c.s - 1.5f, (Random.nextFloat() - 0.5f) * 1.6f, lift + 0.6f, FloatArray(3)); spawn(p[0], p[1], p[2], 0f, -0.5f, 0f, 0.9f, 1f, 0.85f, 0.35f, 0.9f, 0.35f, 0.05f, add = true) }
            }
            // 4b — CONTRECHAMP : il retombe vers nous, onde de choc et poussière
            4 -> {
                sunAt(0f, 6f)
                val w = VCine.world(t); val wt = VCine.W_TAKEOFF
                val s = PAD_S + 40f * (w - wt)
                val air = ((w - wt) / VCine.JUMP_W).coerceIn(0f, 1f)
                val lift = 4f * VCine.JUMP_H * air * (1f - air)
                val c = car(hero, s, 0f, true); c.h = if (air < 1f) lift else 0f
                val landed = t >= VCine.LAND
                val sc = 735f + 29f * (t - VCine.S4C)
                setCam(sc, 2.5f, 0.55f, c.s, 0f, c.h + 1.2f)
                fovL = 40f
                car(pack[0], s - 16f, -3.2f); car(pack[3], s - 24f, 3.4f)
                if (landed && t - VCine.LAND < 0.03f) { kick(0.45f); landing(c) }
                speedFx = if (landed) 0.3f else 0f
            }
            // 5 — BOOST : flammes, coup de zoom, il s'arrache et double
            5 -> {
                sunAt(0f, 4.5f)
                val u = t - VCine.S5
                val b = (u - (VCine.BOOST - VCine.S5)).coerceAtLeast(0f)
                val sc = 900f + 40f * u
                val s = sc + 6.5f + 0.5f * 52f * b * b
                val lat = 1.6f * VCine.smooth((u - 0.55f) / 0.4f)
                val c = car(hero, s, lat, true); c.boost = if (b > 0f) 1f else 0f
                setCam(sc, 0.9f, 1.25f, sc + 30f, 0.4f, 1.0f)
                fovL = 52f + 20f * VCine.smooth(b / 0.25f) * (1f - 0.4f * VCine.smooth((b - 0.6f) / 0.6f))
                car(pack[1], sc + 18f + 0.4f * u, -3.2f); car(pack[2], sc + 31f + 0.6f * u, 0f); car(pack[4], sc + 45f, 3.2f)
                if (b > 0f && b < 0.03f) kick(0.32f)
                if (b > 0f) boostFlames(c)
                speedFx = if (b > 0f) 1f else 0.35f
            }
            // 6 — GRUE : de haut dans le S, le peloton serpente, la caméra descend et relève les yeux vers l'horizon
            6 -> {
                sunAt(-6f, 4f)
                val u = t - VCine.S6
                val sp = 1052f + 40f * u
                val k = VCine.smooth(u / (VCine.S7 - VCine.S6))
                setCam(sp - 26f + 20f * k, 3.5f - 3f * k, 30f - 20f * k, sp + 4f + 110f * k, 0f, 9f * k)
                fovL = 50f
                val lane = floatArrayOf(0f, -3.2f, 3.2f, -1.6f, 1.6f, -4.8f, 4.8f, 0f)
                car(hero, sp + 13f, 0.4f * sin(u * 3f), true)
                for (i in 0 until 7) car(pack[i], sp + 6f - i * 4.6f - (i % 2) * 2.2f, lane[i + 1] + 0.5f * sin(u * 2.4f + i))
            }
            // 7 — LE BOLIDE DU JOUEUR fonce vers la caméra qui recule ; le logo claque
            else -> {
                sunAt(0f, 5f)
                val u = t - VCine.S7
                val sc = 1320f + 32f * u
                val s = sc - 23f + 8.6f * u
                val c = car(hero, s, 0.25f * sin(u * 2.2f), true)
                setCam(sc, 0.3f, VCine.lerp(1.7f, 1.0f, VCine.smooth(u / 1.6f)), s, 0f, 1.15f)
                fovL = 40f
                car(pack[0], s - 13f, -3.2f); car(pack[1], s - 18f, 3.2f); car(pack[3], s - 27f, -1.6f); car(pack[5], s - 34f, 4.8f)
                if (t > VCine.SLAM && t - VCine.SLAM < 0.04f) kick(0.35f)
                speedFx = 0.2f
            }
        }
    }

    /** fond de l'écran titre et des menus : on longe la ligne droite au crépuscule, un bolide passe de temps en temps */
    private fun layoutAmbient(t: Float) {
        roll = 0f; speedFx = 0f; lastShot = -1
        sunAt(-3f, 3.8f)
        val sc = 1450f + 7f * (t % 300f)
        setCam(sc, -1.8f + 0.6f * sin(t * 0.21f), 2.1f + 0.3f * sin(t * 0.13f), sc + 120f, -0.5f + 2f * sin(t * 0.09f), 3.2f)
        fovL = 50f
        val cyc = t % 5.5f
        val k = (t / 5.5f).toInt()
        if (cyc < 3f) car(pack[k % pack.size], sc - 8f + 45f * cyc, if (k % 2 == 0) 3.2f else -4.6f)
        if (t > 0.1f && Random.nextFloat() < 0.5f) { val p = at(sc + 6f + Random.nextFloat() * 30f, (Random.nextFloat() - 0.5f) * 26f, 0.5f + Random.nextFloat() * 5f, FloatArray(3)); spawn(p[0], p[1], p[2], 0.3f, 0.15f, 0f, 3f, 1f, 0.8f, 0.5f, 0.55f, 0.09f, 0.09f, add = true) }
    }

    // ------------------------------------------------------------------ effets
    private val tmpA = FloatArray(3)
    private fun dust(c: Car, k: Float) {
        if (Random.nextFloat() > k) return
        val p = at(c.s - 1f, c.lat + (Random.nextFloat() - 0.5f) * 1.8f, 0.2f, tmpA)
        spawn(p[0], p[1], p[2], 0f, 0.8f, 0f, 0.8f, 0.86f, 0.74f, 0.62f, 0.35f, 0.6f, 2.6f)
    }
    private fun tireSmoke(c: Car, k: Float) {
        val a = headAt(c.s)
        for (side in intArrayOf(-1, 1)) if (Random.nextFloat() < 0.9f * k + 0.1f) {
            val p = at(c.s - 0.9f, c.lat + side * 0.85f, 0.25f, tmpA)
            spawn(p[0], p[1], p[2], (Random.nextFloat() - 0.5f) * 2f - cos(a) * 3f * k, 0.9f + Random.nextFloat() * 1.2f, (Random.nextFloat() - 0.5f) * 2f + sin(a) * 3f * k,
                1.5f + Random.nextFloat() * 0.6f, 0.92f, 0.9f, 0.94f, 0.55f, 0.7f, 4.4f + Random.nextFloat() * 1.5f, drag = 1.2f)
        }
    }
    private fun sparks(c: Car) {
        val a = headAt(c.s)
        repeat(3) {
            val p = at(c.s - 0.8f, c.lat - 0.9f, 0.15f, tmpA)
            val sp = 6f + Random.nextFloat() * 8f
            spawn(p[0], p[1], p[2], -cos(a) * sp * 0.8f + (Random.nextFloat() - 0.5f) * 3f, 1f + Random.nextFloat() * 3f, sin(a) * sp * 0.8f - sin(a + 1.57f) * 6f,
                0.35f + Random.nextFloat() * 0.25f, 1f, 0.72f, 0.25f, 1f, 0.16f, 0.06f, add = true, grav = 14f)
        }
    }
    private fun padBurst() {
        val p = at(PAD_S, 0f, 0.6f, tmpA)
        repeat(26) { val a = Random.nextFloat() * 6.283f; val sp = 3f + Random.nextFloat() * 5f
            spawn(p[0], p[1], p[2], cos(a) * sp, 2f + Random.nextFloat() * 4f, sin(a) * sp, 0.7f + Random.nextFloat() * 0.5f, 1f, 0.82f, 0.25f, 1f, 0.3f, 0.05f, add = true, grav = 6f) }
    }
    private fun landing(c: Car) {
        val p = at(c.s, c.lat, 0.15f, FloatArray(3))
        repeat(34) { val a = Random.nextFloat() * 6.283f; val sp = 4f + Random.nextFloat() * 7f
            spawn(p[0] + cos(a) * 0.8f, p[1], p[2] + sin(a) * 0.8f, cos(a) * sp, 0.6f + Random.nextFloat() * 1.8f, sin(a) * sp, 0.9f + Random.nextFloat() * 0.7f,
                0.84f, 0.72f, 0.58f, 0.5f, 1.0f, 4.5f, drag = 2.2f) }
        ringT = 0f; ringS = c.s; ringLat = c.lat
    }
    private var ringT = -1f; private var ringS = 0f; private var ringLat = 0f
    private fun boostFlames(c: Car) {
        val a = headAt(c.s)
        for (side in intArrayOf(-1, 1)) repeat(2) {
            val p = at(c.s - 1.0f, c.lat + side * 0.55f, 0.45f, tmpA)
            spawn(p[0], p[1], p[2], -sin(a) * 9f + (Random.nextFloat() - 0.5f), (Random.nextFloat() - 0.5f) * 0.6f, -cos(a) * 9f, 0.22f + Random.nextFloat() * 0.12f,
                0.35f, 0.7f, 1f, 1f, 0.75f, 0.15f, add = true)
        }
    }
    private fun stepParticles(dt: Float) {
        if (ringT >= 0f) { ringT += dt; if (ringT > 0.7f) ringT = -1f }
        val it = parts.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt; if (p.life <= 0f) { it.remove(); continue }
            val dr = exp(-p.drag * dt)
            p.vx *= dr; p.vz *= dr; p.vy = p.vy * dr - p.grav * dt
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt
            if (p.y < 0.02f && p.grav > 0f) { p.y = 0.02f; p.vy = -p.vy * 0.3f }
        }
    }

    // ================================================================== ciel (repère NDC tourné du roulis)
    /** renvoie la position NDC du soleil (x, y, visible) */
    private val sunOut = FloatArray(3)
    private fun project(x: Float, y: Float, z: Float, m: FloatArray, out: FloatArray): Boolean {
        val v = floatArrayOf(x, y, z, 1f); val r = FloatArray(4)
        Matrix.multiplyMV(r, 0, m, 0, v, 0)
        if (r[3] <= 1e-4f) return false
        out[0] = r[0] / r[3]; out[1] = r[1] / r[3]; return true
    }
    private fun drawSky(fovV: Float): FloatArray {
        val fx = look[0] - eye[0]; val fz = look[2] - eye[2]; val fl = sqrt(fx * fx + fz * fz).coerceAtLeast(1e-4f)
        val yaw = atan2(fx, fz)
        val hz = FloatArray(2)
        val hzVis = project(eye[0] + fx / fl * 20000f, eye[1], eye[2] + fz / fl * 20000f, mvpN, hz)
        val y0 = if (hzVis) hz[1] else -3f
        val tanV = tan(Math.toRadians(fovV / 2.0)).toFloat(); val tanH = tanV * aspect
        // côté soleil : le dégradé chaud du thème ; dos au soleil : un ciel plus froid
        val sunYaw = atan2(sunDir[0], sunDir[2])
        val warm = (0.5f + 0.5f * cos(yaw - sunYaw)).coerceIn(0f, 1f)
        val sky = theme.sky
        fun band(i: Int): FloatArray { val c = sky[i]; val k = 1f - warm
            return floatArrayOf(c.r * (1f - 0.45f * k) + 0.10f * k, c.g * (1f - 0.35f * k) + 0.06f * k, c.b * (1f - 0.1f * k) + 0.16f * k) }
        val b0 = band(0); val b1 = band(1); val b2 = band(2); val b3 = band(3)
        val top = 3f; val h1 = y0 + 0.95f; val h2 = y0 + 0.45f; val h3 = y0 + 0.14f
        begin()
        q2(-3f, 3f, h1, max(top, h1 + 0.1f), b1, b0); q2(-3f, 3f, h2, h1, b2, b1); q2(-3f, 3f, h3, h2, b3, b2); q2(-3f, 3f, y0 - 0.02f, h3, b3, b3)
        // étoiles naissantes en haut du ciel
        for (i in 0 until 60) { val r1 = (((i + 1) * 7919) % 1000) / 1000f; val r2 = (((i + 3) * 104729) % 1000) / 1000f; val r3 = (((i + 5) * 1299709) % 1000) / 1000f
            val sx = -2.5f + 5f * r1 - (yaw * 0.6f) % 1f; val sy = y0 + 1.0f + 1.6f * r2
            val tw = (0.5f + 0.5f * sin(time * (1.5f + r3 * 3f) + r3 * 20f)) * (1f - warm * 0.5f)
            val sz = 0.004f + 0.004f * r3
            if (sy < 1.4f) q2(sx - sz / aspect, sx + sz / aspect, sy - sz, sy + sz, floatArrayOf(tw, tw * 0.95f, tw * 0.85f), floatArrayOf(tw, tw * 0.95f, tw * 0.85f)) }
        flush(white)
        // soleil rayé (synthwave) là où le place le plan
        var sunVis = false
        if (project(eye[0] + sunDir[0] * 20000f, eye[1] + sunDir[1] * 20000f, eye[2] + sunDir[2] * 20000f, mvpN, sunOut)) {
            val ux = sunOut[0]; val uy = sunOut[1]; val r = 0.42f * (0.7f + 0.3f * (64f / fovL).coerceAtMost(1.6f))
            if (abs(ux) < 1.6f + r && abs(uy) < 1.6f + r) {
                sunVis = true
                val sc = theme.sun
                begin()
                val segs = 40
                for (i in 0 until segs) {
                    val a0 = i * 6.2832f / segs; val a1 = (i + 1) * 6.2832f / segs
                    val k0 = (0.5f + 0.5f * sin(a0)); val k1 = (0.5f + 0.5f * sin(a1))
                    vN(ux, uy, sc.r, sc.g * 0.8f, sc.b * 0.85f, 1f)
                    vN(ux + cos(a0) * r / aspect, uy + sin(a0) * r, sc.r, sc.g * (0.62f + 0.5f * k0), sc.b * (0.55f + 1f * k0), 1f)
                    vN(ux + cos(a1) * r / aspect, uy + sin(a1) * r, sc.r, sc.g * (0.62f + 0.5f * k1), sc.b * (0.55f + 1f * k1), 1f)
                }
                var yy = uy - r * 0.05f; var bnd = r * 0.05f
                while (yy > uy - r) { q2(ux - r / aspect, ux + r / aspect, yy - bnd, yy, b2, b2); yy -= bnd * 2.3f; bnd *= 1.25f }
                flush(white)
            }
        }
        // montagnes : relief en fonction de l'AZIMUT (elles tournent avec la caméra) ; collines sombres devant
        begin()
        for (layer in 0..2) {
            val c = when (layer) { 0 -> theme.mount2; 1 -> theme.mount1; else -> theme.hills }
            val amp = when (layer) { 0 -> 0.20f; 1 -> 0.13f; else -> 0.045f }
            val fade = when (layer) { 0 -> 0.45f; 1 -> 0.25f; else -> 0f }
            val col = floatArrayOf(c.r + (b3[0] - c.r) * fade, c.g + (b3[1] - c.g) * fade, c.b + (b3[2] - c.b) * fade)
            var x = -2.2f
            while (x < 2.2f) {
                val x2 = x + 0.04f
                fun hAt(xx: Float): Float { val a = yaw - atan(xx * tanH) + layer * 1.7f
                    val e = amp * (0.5f + 0.32f * sin(a * 3f + 1f) + 0.18f * sin(a * 8f + layer) + 0.08f * sin(a * 19f))
                    return y0 + e / tanV * 0.55f }
                val ya = hAt(x); val yb = hAt(x2)
                vN(x, y0 - 0.01f, col[0], col[1], col[2], 1f); vN(x2, y0 - 0.01f, col[0], col[1], col[2], 1f); vN(x2, yb, col[0], col[1], col[2], 1f)
                vN(x, y0 - 0.01f, col[0], col[1], col[2], 1f); vN(x2, yb, col[0], col[1], col[2], 1f); vN(x, ya, col[0], col[1], col[2], 1f)
                x = x2
            }
        }
        // sol lointain sous l'horizon (rejoint le brouillard du sol 3D)
        val fg = theme.fog; val g = theme.grass2
        q2(-3f, 3f, -3f, y0, floatArrayOf(g.r * 0.7f + fg.r * 0.3f, g.g * 0.7f + fg.g * 0.3f, g.b * 0.7f + fg.b * 0.3f), floatArrayOf(fg.r * 0.8f + g.r * 0.2f, fg.g * 0.8f + g.g * 0.2f, fg.b * 0.8f + g.b * 0.2f))
        flush(white)
        // la position du soleil, mais dans le repère TOURNÉ (le flare se dessine avec skyM)
        sunOut[2] = if (sunVis) 1f else 0f
        return sunOut
    }

    // ================================================================== sol
    private fun drawGround() {
        val th = theme
        // abscisse du tracé la plus proche de la caméra
        var best = 0; var bd = Float.MAX_VALUE
        var i = 0
        while (i < n) { val dx = px[i] - eye[0]; val dz = pz[i] - eye[2]; val d = dx * dx + dz * dz; if (d < bd) { bd = d; best = i }; i += 3 }
        val sCam = (best + S_MIN).toFloat()
        val SEG = 4f
        val first = ((sCam - 240f) / SEG).toInt(); val last = ((sCam + 420f) / SEG).toInt()
        // grand plan d'herbe sous tout
        begin()
        val gp = th.grass2; val R = 1700f
        vW(eye[0] - R, -0.05f, eye[2] - R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f); vW(eye[0] + R, -0.05f, eye[2] - R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f); vW(eye[0] + R, -0.05f, eye[2] + R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f)
        vW(eye[0] - R, -0.05f, eye[2] - R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f); vW(eye[0] + R, -0.05f, eye[2] + R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f); vW(eye[0] - R, -0.05f, eye[2] + R, gp.r * 0.85f, gp.g * 0.85f, gp.b * 0.85f)
        flush(white)
        val a0 = FloatArray(3); val a1 = FloatArray(3); val b0 = FloatArray(3); val b1 = FloatArray(3)
        fun strip(s0: Float, s1: Float, l0: Float, l1: Float, y: Float, c: C3, k: Float = 1f) {
            at(s0, l0, y, a0); at(s0, l1, y, a1); at(s1, l1, y, b1); at(s1, l0, y, b0)
            val r = c.r * k; val g = c.g * k; val b = c.b * k
            vW(a0[0], a0[1], a0[2], r, g, b); vW(a1[0], a1[1], a1[2], r, g, b); vW(b1[0], b1[1], b1[2], r, g, b)
            vW(a0[0], a0[1], a0[2], r, g, b); vW(b1[0], b1[1], b1[2], r, g, b); vW(b0[0], b0[1], b0[2], r, g, b)
        }
        // bandes d'herbe alternées (repères de vitesse), puis le bitume, les vibreurs rouge/blanc, les pointillés
        begin()
        for (k in first..last) { val s0 = k * SEG; val s1 = s0 + SEG; val c = if (k and 1 == 0) th.grass else th.grass2
            strip(s0, s1, -ROAD - 30f, -ROAD, 0f, c); strip(s0, s1, ROAD, ROAD + 30f, 0f, c); if (nv > MAX_V - 100) { flush(white); begin() } }
        flush(white)
        begin()
        val kerb = C3(0.97f, 0.95f, 0.92f); val line = C3(0.97f, 0.95f, 0.9f)
        for (k in first..last) {
            val s0 = k * SEG; val s1 = s0 + SEG
            strip(s0, s1, -ROAD, ROAD, 0f, if (k and 1 == 0) th.road else th.road2)
            val kc = if (k and 1 == 0) kerb else th.edge
            strip(s0, s1, -ROAD, -ROAD + 0.75f, 0f, kc); strip(s0, s1, ROAD - 0.75f, ROAD, 0f, kc)
            if (k and 1 == 0) for (l in floatArrayOf(-3.2f, 0f, 3.2f)) strip(s0, s1 - 1f, l - 0.09f, l + 0.09f, 0f, line, 0.95f)
            if (nv > MAX_V - 200) { flush(white); begin() }
        }
        flush(white)
    }

    // ================================================================== sprites
    private class Spr(var d: Float, var tex: CTex?, var x: Float, var y: Float, var z: Float, var w: Float, var hgt: Float, var r: Float, var g: Float, var b: Float, var a: Float,
                      var add: Boolean, var rot: Float, var fy0: Float, var fy1: Float, var shTop: Float, var shBot: Float, var dyL: Float, var dyR: Float,
                      var fx0: Float, var fx1: Float, var flip: Boolean, var flat: Boolean, var heading: Float, var flatLen: Float)
    private val sprs = ArrayList<Spr>(900)
    private val sprPool = ArrayList<Spr>(900)
    private var sprN = 0
    private fun spr(tex: CTex?, x: Float, y: Float, z: Float, w: Float, r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f, add: Boolean = false, rot: Float = 0f,
                    hgt: Float = -1f, fy0: Float = 0f, fy1: Float = 1f, shTop: Float = 0f, shBot: Float = 0f, dyL: Float = 0f, dyR: Float = 0f, fx0: Float = 0f, fx1: Float = 1f,
                    flip: Boolean = false, flat: Boolean = false, heading: Float = 0f, flatLen: Float = 0f): Spr {
        val dx = x - eye[0]; val dy = y - eye[1]; val dz = z - eye[2]
        val s = if (sprN < sprPool.size) sprPool[sprN] else Spr(0f, null, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, false, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, false, false, 0f, 0f).also { sprPool.add(it) }
        sprN++
        s.d = dx * dx + dy * dy + dz * dz; s.tex = tex; s.x = x; s.y = y; s.z = z; s.w = w; s.hgt = if (hgt > 0f) hgt else w * (tex?.aspect ?: 1f)
        s.r = r; s.g = g; s.b = b; s.a = a; s.add = add; s.rot = rot; s.fy0 = fy0; s.fy1 = fy1; s.shTop = shTop; s.shBot = shBot; s.dyL = dyL; s.dyR = dyR; s.fx0 = fx0; s.fx1 = fx1
        s.flip = flip; s.flat = flat; s.heading = heading; s.flatLen = flatLen
        sprs.add(s); return s
    }

    private fun drawSprites() {
        sprs.clear(); sprN = 0
        val rx = viewN[0]; val rzz = viewN[8]                // droite de la caméra (sans roulis)
        val fx = -viewN[2]; val fy = -viewN[6]; val fz = -viewN[10]
        val dsc = disc
        // décor : seulement ce qui est devant et à moins de 420 m
        for (d in decor) {
            val dx = d.x - eye[0]; val dz = d.z - eye[2]
            val dd = dx * dx + dz * dz
            if (dd > 420f * 420f) continue
            if (dx * fx + dz * fz < -d.w) continue
            val t = tex[d.tex] ?: continue
            spr(t, d.x, 0f, d.z, d.w, d.shade, d.shade, d.shade)
            if (dd < 160f * 160f && dsc != null && d.tex != "vv_fin_stand") spr(dsc, d.x, 0.01f, d.z, d.w * 0.7f, 0f, 0f, 0f, 0.28f, flat = true, heading = 0f, flatLen = d.w * 0.35f)
        }
        // tremplin du plan 4 (ressort du circuit, halo doré tant qu'il n'a pas servi)
        tex[vroumSpringTex(theme)]?.let { st ->
            val p = at(PAD_S, 0f)
            val dx = p[0] - eye[0]; val dz = p[2] - eye[2]
            if (dx * dx + dz * dz < 300f * 300f) {
                val w = VCine.world(time); val since = w - VCine.W_TAKEOFF
                val sq = if (since > 0f) 1f + 0.5f * exp(-5f * since * 3f) * cos(24f * since * 3f + 3.14f) else 1f + 0.04f * sin(time * 6f)
                if (since < 0f && dsc != null) spr(dsc, p[0], 0.02f, p[2], 4.2f, 1f, 0.8f, 0.25f, 0.55f + 0.25f * sin(time * 9f), add = true, flat = true, heading = headAt(PAD_S), flatLen = 2.4f)
                spr(st, p[0], 0f, p[2], 2.8f, hgt = 2.8f * st.aspect * sq)
            }
        }
        // onde de choc de l'atterrissage
        if (ringT >= 0f) ring?.let { rg -> val k = ringT / 0.7f; val p = at(ringS, ringLat, 0.03f)
            spr(rg, p[0], 0.03f, p[2], 3f + 22f * k, 1f, 0.95f, 0.8f, 0.9f * (1f - k), add = true, flat = true, heading = headAt(ringS), flatLen = (3f + 22f * k) / 2f) }
        // bolides
        for (c in cars) drawCar(c, rx, rzz)
        // particules
        if (dsc != null) for (p in parts) {
            val k = 1f - p.life / p.max
            val sz = p.s0 + (p.s1 - p.s0) * k
            val a = p.a * (if (p.add) (1f - k) else (1f - k) * (1f - k)) * min(1f, k * 8f + 0.2f)
            spr(dsc, p.x, p.y - sz * 0.5f, p.z, sz, p.r, p.g, p.b, a, add = p.add)
        }
        // du plus loin au plus proche (pas de tampon de profondeur)
        sprs.sortByDescending { it.d }
        var cur = -1; var curAdd = false
        begin()
        for (s in sprs) {
            val id = s.tex?.id ?: white
            if (id != cur || s.add != curAdd) { flush(cur); begin(); cur = id; if (s.add != curAdd) { curAdd = s.add; GLES20.glUniform1f(uAdd, if (curAdd) 1f else 0f) } }
            emit(s, rx, rzz, fx, fy, fz)
            if (nv > MAX_V - 32) { flush(cur); begin() }
        }
        flush(cur)
        GLES20.glUniform1f(uAdd, 0f)
    }

    private val cp = FloatArray(3)
    private fun drawCar(c: Car, rx: Float, rzz: Float) {
        val key = VEHICLES[c.v].key
        val p = at(c.s, c.lat, 0f, cp)
        val a = headAt(c.s)
        // de face si la caméra est devant le bolide, de dos sinon
        val toCx = eye[0] - p[0]; val toCz = eye[2] - p[2]
        val front = sin(a) * toCx + cos(a) * toCz > 0f
        val t = (if (c.hero) tex[if (front) "hero_f" else "hero_r"] else null) ?: tex[(if (front) "vf_" else "vr_") + key] ?: tex["vr_$key"] ?: return
        val w = widthOf(c.v) * (if (front) 1.12f else 1f)
        val dsc = disc
        if (dsc != null) spr(dsc, p[0], 0.02f, p[2], w * 1.05f * (1f - 0.04f * c.h).coerceAtLeast(0.5f), 0f, 0f, 0f, (0.5f - 0.04f * c.h).coerceAtLeast(0.15f), flat = true, heading = a, flatLen = w * 0.75f)
        val y = c.h
        // animation des pièces : roues/caisse (roulis), pattes (foulée), ailes (battement), comme en course
        val ph = c.s * (if (key in WALKER_KEYS) 1.35f else if (key == "dragon") 0.9f else 4f)
        val stride = sin(ph)
        val bob = when { key in WALKER_KEYS -> abs(stride) * 0.14f; key == "dragon" -> sin(ph * 0.5f) * 0.12f + 0.12f + 0.4f; else -> abs(sin(ph)) * 0.025f + sin(time * 47f) * 0.01f }
        val rot = c.roll
        // dérapage : l'arrière chasse vers l'extérieur (bas du sprite décalé)
        val slideX = -c.slide * w * 0.18f
        val ghosts = if (c.blur > 0.05f) 3 else 0
        for (gi in ghosts downTo 0) {
            val off = gi * 0.55f * c.blur
            val q = if (gi == 0) p else at(c.s - off, c.lat, 0f, FloatArray(3))
            val al = if (gi == 0) 1f else (0.42f - gi * 0.11f) * c.blur
            val by = y + bob
            when {
                key in WALKER_KEYS -> {
                    val amp = w * 0.06f * stride
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fx0 = 0f, fx1 = 0.6f, fy0 = 0f, fy1 = 0.34f, shBot = amp + slideX)
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fx0 = 0.4f, fx1 = 1f, fy0 = 0f, fy1 = 0.34f, shBot = -amp + slideX)
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fy0 = 0.34f, fy1 = 1f, shTop = w * 0.03f * sin(ph * 2f))
                }
                key == "dragon" -> {
                    val flap = sin(time * 9f) * w * 0.16f
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fx0 = 0f, fx1 = 0.36f, dyL = flap)
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fx0 = 0.64f, fx1 = 1f, dyR = flap)
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fx0 = 0.36f, fx1 = 0.64f)
                }
                else -> {
                    val rl = sin(ph * 0.7f) * w * 0.012f
                    spr(t, q[0], by - bob * 0.6f, q[2], w, a = al, rot = rot, fy0 = 0f, fy1 = 0.3f, dyL = rl, dyR = -rl, shBot = slideX)
                    spr(t, q[0], by, q[2], w, a = al, rot = rot, fy0 = 0.3f, fy1 = 1f, shBot = slideX * 0.4f)
                }
            }
        }
        // boost : cœurs de flamme bleus + halo (additifs) à l'arrière
        if (c.boost > 0f && dsc != null) {
            val fl = 0.75f + 0.25f * sin(time * 60f)
            for (side in floatArrayOf(-1f, 1f)) { val f = at(c.s - 0.7f, c.lat + side * w * 0.24f, y + 0.42f, FloatArray(3))
                spr(dsc, f[0], f[1] - 0.4f, f[2], 0.9f * fl, 0.55f, 0.8f, 1f, 1f, add = true) }
            val gl = at(c.s - 0.9f, c.lat, y + 0.2f, FloatArray(3))
            spr(dsc, gl[0], gl[1] - 1.6f, gl[2], 4.2f, 0.25f, 0.5f, 1f, 0.55f, add = true)
        }
    }

    private fun emit(s: Spr, rx: Float, rzz: Float, fx: Float, fy: Float, fz: Float) {
        val t = s.tex
        val uMax = t?.uMax ?: 1f; val vMax = t?.vMax ?: 1f
        if (s.flat) {
            // décalque au sol orienté selon le cap [heading] : largeur w en travers, longueur 2·flatLen dans le sens de la route
            val ca = cos(s.heading); val sa = sin(s.heading)
            val ax = ca * s.w / 2f; val az = -sa * s.w / 2f           // en travers
            val bx = sa * s.flatLen; val bz = ca * s.flatLen         // dans le sens
            val y = s.y
            vT(s.x - ax - bx, y, s.z - az - bz, 0f, vMax, s); vT(s.x + ax - bx, y, s.z + az - bz, uMax, vMax, s); vT(s.x + ax + bx, y, s.z + az + bz, uMax, 0f, s)
            vT(s.x - ax - bx, y, s.z - az - bz, 0f, vMax, s); vT(s.x + ax + bx, y, s.z + az + bz, uMax, 0f, s); vT(s.x - ax + bx, y, s.z - az + bz, 0f, 0f, s)
            return
        }
        // billboard ancré par le bas : axe horizontal = droite de la caméra, axe vertical = haut de la caméra (penché en plongée)
        val rl = sqrt(rx * rx + rzz * rzz).coerceAtLeast(1e-4f); val ux = rx / rl; val uz = rzz / rl
        // vertical : le haut de la caméra (sans roulis), pour que les sprites restent lisibles vus de haut
        val upx = viewN[1]; val upy = viewN[5]; val upz = viewN[9]
        val hw = s.w / 2f; val h = s.hgt
        val c = cos(Math.toRadians(s.rot.toDouble())).toFloat(); val sn = sin(Math.toRadians(s.rot.toDouble())).toFloat()
        val lx = -hw + s.w * s.fx0; val rxx = -hw + s.w * s.fx1
        val yb = h * s.fy0; val yt = h * s.fy1
        var u0 = uMax * s.fx0; var u1 = uMax * s.fx1
        if (s.flip) { u0 = uMax - u0; u1 = uMax - u1 }
        val vTop = vMax * (1f - s.fy1); val vBot = vMax * (1f - s.fy0)
        // coins dans le plan du sprite (dx vers la droite, dy vers le haut), cisaillements et rotation autour du bas-centre
        fun put(dx0: Float, dy0: Float, u: Float, v: Float) {
            val dx = dx0 * c - dy0 * sn; val dy = dx0 * sn + dy0 * c
            vT(s.x + ux * dx + upx * dy, s.y + upy * dy, s.z + uz * dx + upz * dy, u, v, s)
        }
        val blx = lx + s.shBot; val bly = yb + s.dyL; val brx = rxx + s.shBot; val bry = yb + s.dyR
        val trx = rxx + s.shTop; val tryy = yt + s.dyR; val tlx = lx + s.shTop; val tly = yt + s.dyL
        put(blx, bly, u0, vBot); put(brx, bry, u1, vBot); put(trx, tryy, u1, vTop)
        put(blx, bly, u0, vBot); put(trx, tryy, u1, vTop); put(tlx, tly, u0, vTop)
        @Suppress("UNUSED_EXPRESSION") fx; @Suppress("UNUSED_EXPRESSION") fy; @Suppress("UNUSED_EXPRESSION") fz
    }

    // ================================================================== reflet du soleil / lens flare (additif, repère tourné)
    private fun drawFlare(sun: FloatArray) {
        val dsc = disc ?: return
        if (sun[2] < 0.5f) return
        val sx = sun[0]; val sy = sun[1]
        // occultation : un bolide devant le soleil coupe le flare (il clignote quand la silhouette passe devant)
        var occ = 0f
        val tmp = FloatArray(2)
        for (c in cars) { val p = at(c.s, c.lat, c.h + widthOf(c.v) * 0.45f, FloatArray(3))
            if (project(p[0], p[1], p[2], mvpN, tmp)) { val dx = (tmp[0] - sx) * aspect; val dy = tmp[1] - sy
                val dist = (p[0] - eye[0]).let { it * it } + (p[2] - eye[2]).let { it * it } + (p[1] - eye[1]).let { it * it }
                val rad = widthOf(c.v) * 0.45f / sqrt(dist).coerceAtLeast(0.5f) * 1.6f
                val d = sqrt(dx * dx + dy * dy); if (d < rad) occ = max(occ, 1f - d / rad * 0.6f) } }
        val edge = (1.3f - max(abs(sx), abs(sy))).coerceIn(0f, 1f)
        val k = edge * (1f - 0.85f * occ.coerceIn(0f, 1f))
        if (k <= 0.01f) return
        GLES20.glUniform1f(uAdd, 1f)
        begin()
        fun blob(x: Float, y: Float, r: Float, cr: Float, cg: Float, cb: Float, a: Float, sxk: Float = 1f) {
            val hw = r / aspect * sxk
            vN(x - hw, y - r, cr * a, cg * a, cb * a, 1f, 0f, 1f); vN(x + hw, y - r, cr * a, cg * a, cb * a, 1f, 1f, 1f); vN(x + hw, y + r, cr * a, cg * a, cb * a, 1f, 1f, 0f)
            vN(x - hw, y - r, cr * a, cg * a, cb * a, 1f, 0f, 1f); vN(x + hw, y + r, cr * a, cg * a, cb * a, 1f, 1f, 0f); vN(x - hw, y + r, cr * a, cg * a, cb * a, 1f, 0f, 0f)
        }
        blob(sx, sy, 1.1f, 1f, 0.62f, 0.35f, 0.32f * k)                 // halo chaud
        blob(sx, sy, 0.38f, 1f, 0.9f, 0.7f, 0.42f * k)                  // cœur
        blob(sx, sy, 0.05f, 0.55f, 0.7f, 1f, 0.55f * k, 26f)            // trait anamorphique
        // fantômes alignés soleil -> centre -> au-delà
        val gh = floatArrayOf(0.35f, 0.62f, 1.15f, 1.45f, 1.9f)
        val gs = floatArrayOf(0.08f, 0.16f, 0.06f, 0.22f, 0.12f)
        val gc = arrayOf(floatArrayOf(1f, 0.6f, 0.3f), floatArrayOf(0.5f, 1f, 0.6f), floatArrayOf(0.4f, 0.7f, 1f), floatArrayOf(1f, 0.5f, 0.8f), floatArrayOf(0.7f, 0.6f, 1f))
        for (i in gh.indices) { val x = sx - sx * gh[i] * 1.0f * 1f; val y = sy - sy * gh[i]; blob(x, y, gs[i], gc[i][0], gc[i][1], gc[i][2], 0.16f * k) }
        flush(dsc.id)
        GLES20.glUniform1f(uAdd, 0f)
    }

    // ================================================================== tampon de sommets
    private fun begin() { nv = 0 }
    private fun v(x: Float, y: Float, z: Float, u: Float, vv: Float, r: Float, g: Float, b: Float, a: Float) {
        if (nv >= MAX_V) return
        val i = nv * 9; va[i] = x; va[i + 1] = y; va[i + 2] = z; va[i + 3] = u; va[i + 4] = vv; va[i + 5] = r; va[i + 6] = g; va[i + 7] = b; va[i + 8] = a; nv++
    }
    private fun vW(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float) = v(x, y, z, 0f, 0f, r, g, b, 1f)
    private fun vN(x: Float, y: Float, r: Float, g: Float, b: Float, a: Float, u: Float = 0f, vv: Float = 0f) = v(x, y, 0f, u, vv, r, g, b, a)
    private fun vT(x: Float, y: Float, z: Float, u: Float, vv: Float, s: Spr) = v(x, y, z, u, vv, s.r, s.g, s.b, s.a)
    private fun q2(x0: Float, x1: Float, y0: Float, y1: Float, c0: FloatArray, c1: FloatArray) {
        vN(x0, y0, c0[0], c0[1], c0[2], 1f); vN(x1, y0, c0[0], c0[1], c0[2], 1f); vN(x1, y1, c1[0], c1[1], c1[2], 1f)
        vN(x0, y0, c0[0], c0[1], c0[2], 1f); vN(x1, y1, c1[0], c1[1], c1[2], 1f); vN(x0, y1, c1[0], c1[1], c1[2], 1f)
    }
    private fun flush(texId: Int) {
        if (nv == 0 || texId < 0) { nv = 0; return }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        val stride = 36
        fb.clear(); fb.put(va, 0, nv * 9)
        fb.position(0); GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, fb)
        fb.position(3); GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, stride, fb)
        fb.position(5); GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, stride, fb)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, nv)
        nv = 0
    }

    // ================================================================== GL utilitaires
    private fun buildProgram(): Int {
        val vs = """
            uniform mat4 uMVP; uniform vec3 uEye;
            attribute vec3 aPos; attribute vec2 aUV; attribute vec4 aCol;
            varying vec2 vUV; varying vec4 vCol; varying float vDist;
            void main() { gl_Position = uMVP * vec4(aPos, 1.0); vUV = aUV; vCol = aCol; vDist = length(aPos - uEye); }
        """.trimIndent()
        // sortie pré-multipliée ; uAdd = 1 : alpha de sortie nul -> mélange purement ADDITIF (lueurs, flare, étincelles)
        val fs = """
            precision mediump float;
            uniform sampler2D uTex; uniform float uFog; uniform vec3 uFogColor; uniform float uFogA; uniform float uFogB; uniform float uAdd;
            varying vec2 vUV; varying vec4 vCol; varying float vDist;
            void main() {
                vec4 t = texture2D(uTex, vUV);
                float a = t.a * vCol.a;
                if (a < 0.01) discard;
                vec3 rgb = t.rgb * vCol.rgb * vCol.a;
                float f = clamp((vDist - uFogA) / uFogB, 0.0, 1.0) * uFog;
                rgb = mix(rgb, uFogColor * a, f * (1.0 - uAdd));
                gl_FragColor = vec4(rgb * (1.0 - 0.6 * f * uAdd), a * (1.0 - uAdd));
            }
        """.trimIndent()
        fun compile(type: Int, src: String): Int { val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s); return s }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs)); GLES20.glLinkProgram(p)
        return p
    }
    private fun upload(bmp: Bitmap, mip: Boolean): Int {
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        if (mip) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mip) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        bmp.recycle(); return ids[0]
    }
    private fun makeWhite(): Int { val b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888); b.eraseColor(-1); return upload(b, false) }
    private fun makeDisc(): Int {
        val m = 64; val b = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888); val px = IntArray(m * m)
        for (y in 0 until m) for (x in 0 until m) { val dx = (x + 0.5f) / m * 2f - 1f; val dy = (y + 0.5f) / m * 2f - 1f
            val d = sqrt(dx * dx + dy * dy); val a = (1f - d).coerceIn(0f, 1f); val aa = (a * a * 255f).toInt(); px[y * m + x] = (aa shl 24) or 0xFFFFFF }
        b.setPixels(px, 0, m, 0, 0, m, m); return upload(b, false)
    }
    private fun makeRing(): Int {
        val m = 128; val b = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888); val px = IntArray(m * m)
        for (y in 0 until m) for (x in 0 until m) { val dx = (x + 0.5f) / m - 0.5f; val dy = (y + 0.5f) / m - 0.5f
            val d = sqrt(dx * dx + dy * dy) * 2f; val a = (1f - abs(d - 0.82f) / 0.16f).coerceIn(0f, 1f); val aa = (a * a * 255f).toInt(); px[y * m + x] = (aa shl 24) or 0xFFFFFF }
        b.setPixels(px, 0, m, 0, 0, m, m); return upload(b, false)
    }
    private fun loadTexture(name: String, hue: Float = 0f): CTex? {
        val id = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
        if (id == 0) return null
        val opts = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val src = BitmapFactory.decodeResource(ctx.resources, id, opts) ?: return null
        var pot = 64; while (pot < max(src.width, src.height)) pot *= 2
        val padded = Bitmap.createBitmap(pot, pot, Bitmap.Config.ARGB_8888)
        Canvas(padded).drawBitmap(src, 0f, 0f, if (hue == 0f) null else android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(hueMatrix(hue)) })
        val t = CTex(upload(padded, true), src.width.toFloat() / pot, src.height.toFloat() / pot, src.height.toFloat() / src.width)
        src.recycle()
        return t
    }
}
