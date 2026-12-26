package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Vroum Vrouuuuuuum — rendu VRAI 3D (OpenGL ES 2.0) :
//  - route, sol et collines = géométrie 3D en mètres, caméra en perspective,
//    z-buffer réel (les sprites sont occultés par les collines),
//  - sprites 2D pixel-art = billboards texturés posés au sol (2 frames d'animation),
//  - brouillard de profondeur dans le shader, ciel synthwave + soleil + montagnes.
// Le modèle de jeu ([VroumGame]) est mis à jour sur le thread GL à chaque image.
// ===========================================================================

internal class VroumGlView(ctx: Context, game: VroumGame) : PacedGlView(ctx) {
    val renderer = VroumRenderer(ctx, game)
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

private class Tex(val id: Int, val uMax: Float, val vMax: Float, val aspect: Float /* h/w du sprite */)

internal class VroumRenderer(private val ctx: Context, private val game: VroumGame) : GLSurfaceView.Renderer {
    @Volatile var paused = false
    private var program = 0
    private var aPos = 0; private var aUV = 0; private var aCol = 0
    private var uMVP = 0; private var uTex = 0; private var uFog = 0; private var uFogColor = 0; private var uEye = 0; private var uFogA = 0; private var uFogB = 0
    private var white = 0
    // ouvrages du circuit (tunnels, ponts) et lumière du moment de la course
    private val day = VDayNow(game.theme)
    private val scape = VroumScape(this, game, day)
    private var uDay = 0; private var uTun = 0; private var uTunLit = 0; private var uDeep = 0; private var uLamp = 0
    internal val whiteId: Int get() = white
    internal val discId: Int get() = disc?.id ?: white
    private var disc: Tex? = null          // disque doux (ombres, particules, halos)
    private var ring: Tex? = null          // anneau doux (onde de choc d'atterrissage)
    private var checker: Tex? = null       // damier 16 × 3 (bandeau de l'arche, bande sur la route)
    private var checkerPole: Tex? = null   // damier 2 × 13 (piliers de l'arche)
    private val tex = HashMap<String, Tex>()
    // public animé (voir VroumCrowd) : sprites des spectateurs, tribune vide et atlas de ses spectateurs détachés
    private val crowd = VroumCrowd(this, game)
    private val cheerTex = arrayOfNulls<Tex>(CHEER_KEYS.size)
    private var standEmpty: Tex? = null
    private var standTex: Tex? = null
    private var crowdTex: Tex? = null
    private val proj = FloatArray(16); private val view = FloatArray(16); private val mvp = FloatArray(16); private val ident = FloatArray(16)
    // Duel face à face (portrait) : la vue du joueur du HAUT est tournée de 180° (x -> -x, y -> -y en clip).
    // Rotation et non miroir : l'ordre des faces est conservé. Seules les matrices ENVOYÉES au GPU tournent ;
    // [mvp] reste droit pour projectTexts (le calque Compose de cette moitié tourne de son côté).
    @Volatile var flip = false
    private val rot180 = FloatArray(16).also { Matrix.setIdentityM(it, 0); it[0] = -1f; it[5] = -1f }
    private val mvpGpu = FloatArray(16)
    private var aspectRatio = 1f
    private var lastNs = 0L
    private var viewW = 1; private var viewH = 1

    private val MAX_VERTS = 20000
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(MAX_VERTS * 9 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var nVerts = 0
    // les sommets s'accumulent dans un tableau, recopié d'un bloc dans le tampon au moment du tracé (bien plus rapide
    // que neuf put() par sommet : le public des tribunes en ajoute des milliers)
    private val va = FloatArray(MAX_VERTS * 9)
    private var fovExtra = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = buildProgram()
        aPos = GLES20.glGetAttribLocation(program, "aPos"); aUV = GLES20.glGetAttribLocation(program, "aUV"); aCol = GLES20.glGetAttribLocation(program, "aCol")
        uMVP = GLES20.glGetUniformLocation(program, "uMVP"); uTex = GLES20.glGetUniformLocation(program, "uTex")
        uFog = GLES20.glGetUniformLocation(program, "uFog"); uFogColor = GLES20.glGetUniformLocation(program, "uFogColor"); uEye = GLES20.glGetUniformLocation(program, "uEye")
        uFogA = GLES20.glGetUniformLocation(program, "uFogA"); uFogB = GLES20.glGetUniformLocation(program, "uFogB")
        uDay = GLES20.glGetUniformLocation(program, "uDay"); uTun = GLES20.glGetUniformLocation(program, "uTun"); uTunLit = GLES20.glGetUniformLocation(program, "uTunLit")
        uDeep = GLES20.glGetUniformLocation(program, "uDeep"); uLamp = GLES20.glGetUniformLocation(program, "uLamp")
        white = makeWhiteTexture()
        disc = Tex(makeSoftDisc(), 1f, 1f, 1f)
        ring = Tex(makeSoftRing(), 1f, 1f, 1f)
        checker = Tex(makeChecker(16, 3), 1f, 1f, 3f / 16f)
        checkerPole = Tex(makeChecker(2, 13), 1f, 1f, 13f / 2f)
        tex.clear()
        val names = ArrayList<String>()
        for (v in VEHICLES) names.add("vr_${v.key}")
        names.add("vr_${VEHICLES[game.vehicle].key}_cannon")
        for (e in ENEMY_KEYS) names.add("vr_$e")
        for (e in ONCOMING_KEYS) names.add("vr_$e")
        // seulement le circuit en cours : avec 20 circuits, tout charger prendrait des dizaines de Mo de textures
        game.theme.let { t -> for (d in t.decor) names.add("vr_${d.first}"); names.addAll(t.picks); names.add(t.holeTex); names.add(t.logTex); names.add(t.rampTex); names.add(vroumSpringTex(t)); names.addAll(t.crossers) }
        for (w in VWeapon.values()) if (w.tex.isNotEmpty()) names.add(w.tex)
        names.add("vv_itembox"); names.add("vv_jg_boulder"); names.add("vr_rock")
        for (p in PASSENGER_KEYS) names.add("vv_$p")
        for (c in CHEER_KEYS) names.add("vv_$c")
        names.add("vv_fin_stand"); names.add("vv_fin_tyres"); names.add("vv_fin_stand_empty"); names.add("vv_fin_crowd")
        game.setDef?.let { if (it.tex.isNotEmpty()) names.add(it.tex) }
        for (n in listOf("vv_fuel", "vv_star", "vv_turbo", "vv_puddle", "vv_flag", "vv_cannon", "vv_superboost", "vv_hole", "vv_log")) names.add(n)
        for (n in names.distinct()) loadTexture(n)?.let { tex[n] = it }
        for (i in CHEER_KEYS.indices) cheerTex[i] = tex["vv_" + CHEER_KEYS[i]]
        // le public des tribunes ne s'anime que si la tribune vide ET l'atlas sont là (sinon : la tribune peinte, figée)
        crowdTex = tex["vv_fin_crowd"]; standEmpty = if (crowdTex != null) tex["vv_fin_stand_empty"] else null
        if (standEmpty == null) crowdTex = null
        standTex = tex["vv_fin_stand"]
        scape.load()
        // peinture du garage : le bolide du joueur a sa propre texture, teinte tournée
        if (game.paintHue != 0f) { val k = VEHICLES[game.vehicle].key
            loadTexture("vr_$k", game.paintHue)?.let { tex["me"] = it }; loadTexture("vr_${k}_cannon", game.paintHue)?.let { tex["me_cannon"] = it } }
        Matrix.setIdentityM(ident, 0)
        GLES20.glEnable(GLES20.GL_BLEND)
        // Les bitmaps Android sont PRÉ-MULTIPLIÉS (GLUtils les envoie tels quels) : blending (1, 1-a).
        // Avec (a, 1-a) l'alpha était appliqué deux fois -> franges sombres et « cadre » gris autour
        // des sprites au loin (les mipmaps moyennent avec le noir transparent).
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        lastNs = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        viewW = width; viewH = height; if (Quality.light) scape.lite = true
        aspectRatio = width.toFloat() / max(1, height)
        // paysage (tablette) : champ vertical réduit -> la route occupe la largeur, le bolide reste gros
        game.wide = width > height
        Matrix.perspectiveM(proj, 0, if (game.wide) 40f else 64f, aspectRatio, 1.0f, 600f)   // (recalculée à chaque image avec le zoom de boost)
        // La caméra regarde vers +z : en repère main droite, +x pointe alors vers la GAUCHE de
        // l'écran. On miroir l'axe x de la projection pour que voie 0 = gauche, voie 2 = droite.
        Matrix.scaleM(proj, 0, if (game.mirror) 1f else -1f, 1f, 1f)
    }

    // Dans un tunnel, une image sur quinze est chronométrée en entier (carte graphique comprise) ; si presque toutes dépassent
    // 9 ms, le tunnel s'allège pour de bon. Rien d'autre ne change.
    private var slowN = 0; private var seenN = 0
    private fun adapt(t0: Long) { GLES20.glFinish(); seenN++; if (System.nanoTime() - t0 > 9_000_000L) slowN++
        if (seenN >= 6) { if (slowN >= 5 && !Quality.fine) scape.lite = true; seenN = 0; slowN = 0 } }

    override fun onDrawFrame(gl: GL10?) {
        val now0 = System.nanoTime()
        val now = FramePacer.glTime()
        val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNs = now
        if (!paused && dt > 0f) game.update(dt)

        val th = game.theme
        day.set(VDayNow.progress(game.dist, game.endless)); scape.frame(game.dist)
        GLES20.glClearColor(day.sky[0], day.sky[1], day.sky[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aUV); GLES20.glEnableVertexAttribArray(aCol)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glUniform1i(uTex, 0)
        GLES20.glUniform3f(uFogColor, day.fog[0], day.fog[1], day.fog[2])
        light(false); GLES20.glUniform3f(uDeep, scape.b.deep.r, scape.b.deep.g, scape.b.deep.b); GLES20.glUniform3f(uLamp, scape.b.lamp.r * 0.75f, scape.b.lamp.g * 0.75f, scape.b.lamp.b * 0.75f)
        GLES20.glUniform4f(uTun, -9000f, -8000f, 0f, 0f)
        // tempête de sable (désert) : le brouillard se rapproche par vagues
        val storm = game.storm
        GLES20.glUniform1f(uFogA, 90f - 72f * storm); GLES20.glUniform1f(uFogB, 230f - 165f * storm)
        // coup de zoom inverse pendant un boost : le champ s'élargit (sensation de vitesse), lissé
        val wantExtra = game.boostLevel * 6f + game.flow * 6f + (if (game.boosting) 8f else 0f)      // le champ s'ouvre avec l'élan : sensation de vitesse
        fovExtra += (wantExtra - fovExtra) * min(1f, dt * 6f)
        Matrix.perspectiveM(proj, 0, (if (game.wide) 40f else 64f) + fovExtra, aspectRatio, 1.0f, 600f)
        Matrix.scaleM(proj, 0, if (game.mirror) 1f else -1f, 1f, 1f)

        // ---------- caméra : suit le sol (collines), regarde loin pour que le bolide reste bas ;
        //            pendant le décompte elle DESCEND en douceur depuis le ciel ----------
        // Caméra de poursuite HAUTE (≈ 8,5 m, inclinée ~12° vers le bas) : le bolide (18 m devant)
        // apparaît petit et bas à l'écran, la route et ce qui arrive occupent la vue.
        val s = game.dist
        val k = (game.introT / VroumGame.INTRO_DUR).coerceIn(0f, 1f)
        val ease = k * k
        val wide = game.wide
        val camZ = if (wide) -2f * ease else -8f * ease
        // portrait : caméra haute, regard plongeant -> le bolide est bas à l'écran (≈ 70 % de la hauteur)
        // paysage : caméra plus basse, plus proche, champ étroit -> la route remplit la largeur, le bolide reste gros
        // (elle se baisse un peu sous une voûte, et se hausse en abordant une bosse pour voir par-dessus)
        val camY = game.groundY(s) + (if (wide) 5.2f + 5.0f * ease else 8.5f - scape.duck() + 16.5f * ease) + game.road.cameraLift(s)
        val camX = 0f
        val lookZ = if (wide) 46f else 60f
        val lookY = game.groundY(s + lookZ) - (if (wide) 2.0f + 3.0f * ease else 4.0f + 9.5f * ease)
        val lookX = game.xCenter(lookZ) * 0.6f
        val shk = game.shake * 0.004f
        val sx = if (shk > 0f) (Math.random().toFloat() - 0.5f) * shk else 0f
        val sy = if (shk > 0f) (Math.random().toFloat() - 0.5f) * shk else 0f
        Matrix.setLookAtM(view, 0, camX + sx, camY + sy, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)
        GLES20.glUniform3f(uEye, camX, camY, camZ)

        val flipNow = flip
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, if (flipNow) rot180 else ident, 0)
        GLES20.glUniform1f(uFog, 0f)
        drawSky()

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(true)
        if (flipNow) Matrix.multiplyMM(mvpGpu, 0, rot180, 0, mvp, 0)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, if (flipNow) mvpGpu else mvp, 0)
        GLES20.glUniform1f(uFog, 1f)
        // l'étendue du tunnel en vue (repère de la caméra) : dedans, la brume est sombre et la lumière vient des lampes
        val inside = scape.tunA >= 0f
        fun tunnel(on: Boolean) = GLES20.glUniform4f(uTun, if (on) scape.tunA - s else -9000f, if (on) scape.tunB - s else -8000f, lampPhase(s), 0f)
        light(true); tunnel(inside)
        drawTerrain(s)
        if (inside) { tunnel(false); scape.portal(); tunnel(true); scape.tube() }
        light(false)
        GLES20.glDepthMask(false)
        scape.glows()
        drawSprites()
        val dz = scape.dazzle()
        if (dz > 0.01f) {
            // sortie du tunnel : les yeux s'habituent (voile clair, plus fort vers le ciel que sur la route)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glUniform1f(uFog, 0f); GLES20.glUniformMatrix4fv(uMVP, 1, false, if (flipNow) rot180 else ident, 0)
            val r = 0.5f + 0.5f * day.sky[9]; val gg = 0.5f + 0.5f * day.sky[10]; val b = 0.5f + 0.5f * day.sky[11]
            begin()
            for (k in 0..1) { val y0 = if (k == 0) -1f else 0.1f; val y1 = if (k == 0) 0.1f else 1f; val a0 = dz * (if (k == 0) 0.04f else 0.27f); val a1 = dz * (if (k == 0) 0.27f else 0.46f)
                vert(-1f, y0, 0f, 0f, 0f, r, gg, b, a0); vert(1f, y0, 0f, 0f, 0f, r, gg, b, a0); vert(1f, y1, 0f, 0f, 0f, r, gg, b, a1)
                vert(-1f, y0, 0f, 0f, 0f, r, gg, b, a0); vert(1f, y1, 0f, 0f, 0f, r, gg, b, a1); vert(-1f, y1, 0f, 0f, 0f, r, gg, b, a1) }
            flush(white)
        }
        GLES20.glDepthMask(true)

        projectTexts()
        if (inside && !scape.lite && game.frame % 15 == 0) adapt(now0)
        game.frame++
    }

    /** Lumière du tracé suivant : celle du jour et des lampes ([on]), ou neutre (sprites, lueurs : leur teinte est déjà prête). */
    private fun light(on: Boolean) {
        if (on) GLES20.glUniform3f(uDay, day.light[0], day.light[1], day.light[2]) else GLES20.glUniform3f(uDay, 1f, 1f, 1f)
        GLES20.glUniform1f(uTunLit, if (on) 1f else 0f)
    }
    private fun lampPhase(s: Float): Float = s % VRoad.LAMP
    internal fun depthWrite(on: Boolean) = GLES20.glDepthMask(on)
    internal fun additive(on: Boolean) = GLES20.glBlendFunc(GLES20.GL_ONE, if (on) GLES20.GL_ONE else GLES20.GL_ONE_MINUS_SRC_ALPHA)

    // ------------------------------------------------------------------ ciel
    private fun drawSky() {
        val th = game.theme
        val hz = projectNdcY(game.xCenter(500f), game.groundY(game.dist + 500f), 500f)
        val cv = game.curve
        val t = game.elapsed
        begin()
        // dégradé en 4 bandes (couleurs du thème, du haut vers l'horizon)
        val c = day.sky
        val top = 1f; val h1 = hz + (1f - hz) * 0.70f; val h2 = hz + (1f - hz) * 0.38f; val h3 = hz + (1f - hz) * 0.14f
        quadNdc(-1f, 1f, h1, top, c[3], c[4], c[5], c[0], c[1], c[2])
        quadNdc(-1f, 1f, h2, h1, c[6], c[7], c[8], c[3], c[4], c[5])
        quadNdc(-1f, 1f, h3, h2, (c[6] + c[9]) / 2f, (c[7] + c[10]) / 2f, (c[8] + c[11]) / 2f, c[6], c[7], c[8])
        quadNdc(-1f, 1f, hz, h3, c[9], c[10], c[11], (c[6] + c[9]) / 2f, (c[7] + c[10]) / 2f, (c[8] + c[11]) / 2f)
        val lt = day.light
        quadNdc(-1f, 1f, -1f, hz, th.grass.r * lt[0], th.grass.g * lt[1], th.grass.b * lt[2], th.grass.r * lt[0], th.grass.g * lt[1], th.grass.b * lt[2])
        // étoiles qui scintillent (thèmes nocturnes / synthwave)
        val starA = day.stars
        if (starA > 0.02f) for (i in 0 until (if (th.night || !th.stars) 110 else 70)) {
            val r1 = (((i + 1) * 7919) % 1000) / 1000f; val r2 = (((i + 3) * 104729) % 1000) / 1000f; val r3 = (((i + 5) * 1299709) % 1000) / 1000f
            val sx = -1f + 2f * r1 - cv * 0.03f; val sy = h2 + (1f - h2) * r2
            val tw = 0.55f + 0.45f * sin(t * (1.5f + r3 * 3f) + r3 * 20f)
            val sz = (0.003f + 0.004f * r3) * tw
            // (elles s'allument une à une quand le ciel s'assombrit, les plus hautes d'abord)
            val a = ((starA * 1.6f - 0.6f * (1f - r2) - 0.0f) ).coerceIn(0f, 1f)
            if (a > 0.02f) quadA(sx - sz / aspectRatio, sx + sz / aspectRatio, sy - sz, sy + sz, 1f, 0.95f, 0.85f, a)
        }
        // voiles de nuages fins (bandes translucides qui dérivent) : teinte = bande médiane éclaircie
        val cr = min(1f, c[6] * 1.12f + 0.12f); val cg = min(1f, c[7] * 1.12f + 0.12f); val cb = min(1f, c[8] * 1.12f + 0.12f)
        for (i in 0 until 5) {
            val yy = h2 + (h1 - h2) * (0.15f + 0.2f * i) ; val xx = ((t * 0.01f * (1 + i % 2) + i * 0.37f) % 2.4f) - 1.2f
            val hw = 0.35f + 0.1f * (i % 3); val hh = 0.012f + 0.006f * (i % 2)
            vertNdc(xx - hw, yy, cr, cg, cb); vertNdc(xx + hw, yy, cr, cg, cb); vertNdc(xx + hw * 0.7f, yy + hh, cr, cg, cb)
            vertNdc(xx - hw, yy, cr, cg, cb); vertNdc(xx + hw * 0.7f, yy + hh, cr, cg, cb); vertNdc(xx - hw * 0.6f, yy + hh, cr, cg, cb)
        }
        flush(white)
        // astre : soleil dégradé (rayé synthwave) ou lune/disque pâle
        val sunX = -cv * 0.25f; val sunR = th.sunR; val sunY = hz + sunR * day.sunUp
        val su = day.sun
        // halo de l'astre, et la lune qui se lève quand la nuit tombe
        val d = disc
        if (d != null) {
            begin()
            val hr = sunR * 2.6f; glowNdc(sunX, sunY, hr, su[0], su[1], su[2], 0.42f * ((day.sunUp + 1.6f) / 1.6f).coerceIn(0f, 1f))
            val m = day.moon
            if (m > 0f) { val mx = 0.46f - cv * 0.25f; val my = hz + 0.10f + 0.42f * m; glowNdc(mx, my, 0.34f, 0.75f, 0.85f, 1f, 0.30f * m); glowNdc(mx, my, 0.125f, 1f, 0.98f, 0.88f, m); glowNdc(mx, my, 0.118f, 1f, 0.98f, 0.88f, m) }
            flush(d.id)
        }
        begin()
        val n = 128        // (assez de côtés pour un disque bien rond, même en grand)
        for (i in 0 until n) {
            val a0 = i * 2f * Math.PI.toFloat() / n; val a1 = (i + 1) * 2f * Math.PI.toFloat() / n
            val y0 = sunY + sin(a0) * sunR; val y1 = sunY + sin(a1) * sunR
            val k0 = ((y0 - (sunY - sunR)) / (2 * sunR)).coerceIn(0f, 1f); val k1 = ((y1 - (sunY - sunR)) / (2 * sunR)).coerceIn(0f, 1f)
            vertNdc(sunX, sunY, su[0], su[1], su[2])
            if (th.stripes) {
                vertNdc(sunX + cos(a0) * sunR / aspectRatio, y0, su[0], su[1] * (0.65f + 0.45f * k0), su[2] * (0.6f + 1f * k0))
                vertNdc(sunX + cos(a1) * sunR / aspectRatio, y1, su[0], su[1] * (0.65f + 0.45f * k1), su[2] * (0.6f + 1f * k1))
            } else {
                vertNdc(sunX + cos(a0) * sunR / aspectRatio, y0, su[0] * 0.92f, su[1] * 0.92f, su[2])
                vertNdc(sunX + cos(a1) * sunR / aspectRatio, y1, su[0] * 0.92f, su[1] * 0.92f, su[2])
            }
        }
        flush(white)
        begin()
        if (th.stripes) {
            var yy = sunY - sunR * 0.05f; var band = sunR * 0.05f
            while (yy > sunY - sunR) { quadNdc(sunX - sunR / aspectRatio, sunX + sunR / aspectRatio, yy - band, yy, c[6] * 0.8f, c[7] * 0.8f, c[8] * 0.9f, c[6] * 0.8f, c[7] * 0.8f, c[8] * 0.9f); yy -= band * 2.3f; band *= 1.25f }
        }
        // le relief lointain prend la lumière du moment et se fond un peu dans le ciel
        fun far(m: C3, k: Float, i: Int): Float { val v = if (i == 0) m.r else if (i == 1) m.g else m.b; return (v * lt[i]) * (1f - 0.22f * k) + c[6 + i] * 0.22f * k }
        val dk = day.k
        val m1r = far(th.mount1, dk, 0); val m1g = far(th.mount1, dk, 1); val m1b = far(th.mount1, dk, 2)
        val m2r = far(th.mount2, dk, 0); val m2g = far(th.mount2, dk, 1); val m2b = far(th.mount2, dk, 2)
        if (th.skyline) {
            // Tokyo : silhouettes de gratte-ciel avec fenêtres allumées (déterministes)
            var x = -1.1f; var i = 0
            while (x < 1.1f) {
                val w = 0.05f + (((i * 7919) % 100) / 100f) * 0.09f
                val hgt = 0.06f + (((i * 104729) % 100) / 100f) * 0.30f
                val bx = x - cv * 0.12f
                val r = if (i % 2 == 0) m1r else m2r; val g = if (i % 2 == 0) m1g else m2g; val b = if (i % 2 == 0) m1b else m2b
                quadNdc(bx, bx + w, hz - 0.02f, hz + hgt, r, g, b, r, g, b)
                // fenêtres
                var wy = hz + 0.02f; var row = 0
                while (wy < hz + hgt - 0.02f) {
                    var wx = bx + 0.008f; var col = 0
                    while (wx < bx + w - 0.012f) {
                        val on = (((i * 31 + row * 17 + col * 7) % 5) != 0)
                        if (on) { val neon = (i + col) % 3; val (nr, ng, nb) = when (neon) { 0 -> Triple(1f, 0.85f, 0.4f); 1 -> Triple(0.4f, 0.95f, 1f); else -> Triple(1f, 0.45f, 0.8f) }
                            quadNdc(wx, wx + 0.007f, wy, wy + 0.012f, nr, ng, nb, nr, ng, nb) }
                        wx += 0.016f; col++
                    }
                    wy += 0.024f; row++
                }
                x += w + 0.012f; i++
            }
        } else {
            for (layer in 0..1) {
                val amp = if (layer == 0) 0.30f else 0.19f
                val off = -cv * (if (layer == 0) 0.10f else 0.22f)
                val r = if (layer == 0) m1r else m2r; val g = if (layer == 0) m1g else m2g; val b = if (layer == 0) m1b else m2b
                var x = -1.05f
                while (x < 1.05f) {
                    val x2 = x + 0.05f
                    val hh1 = hz + amp * (0.55f + 0.45f * sin((x + off) * 6.3f + layer) + 0.3f * sin((x + off) * 15f + 2f * layer))
                    val hh2 = hz + amp * (0.55f + 0.45f * sin((x2 + off) * 6.3f + layer) + 0.3f * sin((x2 + off) * 15f + 2f * layer))
                    vertNdc(x, hz - 0.02f, r, g, b); vertNdc(x2, hz - 0.02f, r, g, b); vertNdc(x2, hh2, r, g, b)
                    vertNdc(x, hz - 0.02f, r, g, b); vertNdc(x2, hh2, r, g, b); vertNdc(x, hh1, r, g, b)
                    x = x2
                }
            }
        }
        var x = -1.05f
        val hr = th.hills.r * lt[0]; val hg = th.hills.g * lt[1]; val hb = th.hills.b * lt[2]
        while (x < 1.05f) {
            val x2 = x + 0.03f
            val hh1 = hz + 0.035f * (0.6f + 0.4f * sin(x * 50f - cv * 4f)); val hh2 = hz + 0.035f * (0.6f + 0.4f * sin(x2 * 50f - cv * 4f))
            vertNdc(x, hz - 0.02f, hr, hg, hb); vertNdc(x2, hz - 0.02f, hr, hg, hb); vertNdc(x2, hh2, hr, hg, hb)
            vertNdc(x, hz - 0.02f, hr, hg, hb); vertNdc(x2, hh2, hr, hg, hb); vertNdc(x, hh1, hr, hg, hb)
            x = x2
        }
        flush(white)
    }

    // --------------------------------------------------------------- terrain
    private fun drawTerrain(s: Float) {
        val SEG = 5f
        val lane = VroumGame.LANE_M
        val road = game.road
        scape.bridges(under = true)
        begin()
        val first = floor(s / SEG).toInt()
        for (i in first - 2..first + 64) {
            val zw0 = i * SEG; val zw1 = zw0 + SEG
            val z0 = zw0 - s; val z1 = zw1 - s
            if (z1 < -12f) continue
            // largeur de route par segment (élargissement progressif 3 -> 5 -> 7 voies en paysage)
            val half0 = game.roadHalfAt(zw0); val half1 = game.roadHalfAt(zw1); val half = half0
            val nl = game.lanesAt(zw1)
            val y0 = game.groundY(zw0); val y1 = game.groundY(zw1)
            val cx0 = game.xCenter(z0); val cx1 = game.xCenter(z1)
            val even = (i and 1) == 0
            val slope = ((y1 - y0) / SEG).coerceIn(-0.3f, 0.3f)
            val sh = 1f + slope * 0.8f
            val th = game.theme
            val gc = if (even) th.grass else th.grass2; val rc = if (even) th.road else th.road2
            val (gr, gg, gb) = Triple(gc.r * sh, gc.g * sh, gc.b * sh)
            // route arc-en-ciel (espace) : la teinte glisse de segment en segment
            val (rr, rg, rb) = if (th.trait.rainbow) game.rainbow(i * 0.045f).let { (a, b, c) -> Triple((0.25f + 0.6f * a) * sh, (0.25f + 0.6f * b) * sh, (0.3f + 0.6f * c) * sh) } else Triple(rc.r * sh, rc.g * sh, rc.b * sh)
            val gap0 = road.gap(zw0); val gap1 = road.gap(zw1)
            if (gap0 > 0f || gap1 > 0f) {
                // pont : plus de bas-côté, la berge plonge (matière de terre) puis c'est le vide, déjà dessiné
                if (gap0 < 1f || gap1 < 1f) { flush(white); scape.bank(zw0, zw1, cx0, cx1, half0, half1, y0, y1, gap0, gap1, gr, gg, gb); flush(scape.bankTex); begin() }
            } else {
            quad3(cx0 - 90f, y0 + 1.2f, z0, cx0 - half0, y0, z0, cx1 - half1, y1, z1, cx1 - 90f, y1 + 1.2f, z1, gr, gg, gb)
            quad3(cx0 + half0, y0, z0, cx0 + 90f, y0 + 1.2f, z0, cx1 + 90f, y1 + 1.2f, z1, cx1 + half1, y1, z1, gr, gg, gb)
            }
            quad3(cx0 - half0, y0, z0, cx0 + half0, y0, z0, cx1 + half1, y1, z1, cx1 - half1, y1, z1, rr, rg, rb)
            val (br, bg, bb) = if (even) Triple(0.96f, 0.94f, 0.90f) else Triple(th.edge.r, th.edge.g, th.edge.b)
            quad3(cx0 - half0, y0 + 0.03f, z0, cx0 - half0 + 0.5f, y0 + 0.03f, z0, cx1 - half1 + 0.5f, y1 + 0.03f, z1, cx1 - half1, y1 + 0.03f, z1, br, bg, bb)
            quad3(cx0 + half0 - 0.5f, y0 + 0.03f, z0, cx0 + half0, y0 + 0.03f, z0, cx1 + half1, y1 + 0.03f, z1, cx1 + half1 - 0.5f, y1 + 0.03f, z1, br, bg, bb)
            if (even && half1 - half0 < 0.01f) for (k in 1 until nl) {
                val off = (k - nl / 2f) * lane
                val lx0 = cx0 + off; val lx1 = cx1 + off
                quad3(lx0 - 0.09f, y0 + 0.035f, z0, lx0 + 0.09f, y0 + 0.035f, z0, lx1 + 0.09f, y1 + 0.035f, z1, lx1 - 0.09f, y1 + 0.035f, z1, 0.96f, 0.94f, 0.90f)
            }
            @Suppress("UNUSED_VARIABLE") val unusedHalf = half
            if (nVerts > MAX_VERTS - 200) { flush(white); begin() }
        }
        flush(white)
        scape.bridges(under = false)
    }

    // --------------------------------------------------------------- sprites
    /** Sprite 3D : billboard vertical (par défaut) ou décalque À PLAT sur le sol (ombres, flaques, flèches, onde de choc). */
    private class Bill(val z: Float, val x: Float, val y: Float, val w: Float, val tex: Tex?, val alpha: Float, val r: Float, val g: Float, val b: Float,
                       val squash: Float = 1f, val stretch: Float = 1f, val flat: Boolean = false, val rot: Float = 0f, val flip: Boolean = false,
                       // « rig » : morceau du sprite (fractions 0..1, x gauche→droite, y bas→haut), cisaillements horizontaux
                       // des bords haut/bas et décalages verticaux des bords gauche/droit — permet jambes, ailes, suspension
                       val fx0: Float = 0f, val fx1: Float = 1f, val fy0: Float = 0f, val fy1: Float = 1f,
                       val shTop: Float = 0f, val shBot: Float = 0f, val dyL: Float = 0f, val dyR: Float = 0f,
                       // public animé : spectateur du bord de route [cheer], ou tribune ([crowd] 1 = bord de piste, 2 = fond) et sa graine
                       val cheer: VDecor? = null, val crowd: Int = 0, val seed: Float = 0f,
                       // losange vertical centré sur (x, y), de diagonale [w] (balise d'alerte des dangers)
                       val diamond: Boolean = false,
                       // décor : sa teinte porte déjà la lumière du moment
                       val scenery: Boolean = false)
    private val bills = ArrayList<Bill>(400)
    /** Décor qui n'a pas sa place là : dans la colline d'un tunnel, ou au-dessus du vide d'un pont (fixe dans le monde : rien ne surgit). */
    private fun offRoad(d: VDecor, s: Float): Boolean {
        val zw = s + d.z; val road = game.road
        if (d.special != 0) return false
        if (road.over(VKind.BRIDGE, zw, 1.5f)) return true
        if (!road.over(VKind.TUNNEL, zw, 3f)) return false
        // tunnel de verre : on voit les fonds marins à travers, s'ils ne touchent pas la paroi
        if (!scape.glass || d.kind < 0 || d.cheer >= 0 || d.flag) return true
        return abs(d.lateral) - game.theme.decor[d.kind % game.theme.decor.size].second * 1.6f < game.roadHalfAt(zw) + 2.2f
    }

    private fun drawSprites() {
        bills.clear()
        val g = game
        val s = g.dist
        fun ground(z: Float) = g.groundY(s + z)
        crowd.frame()
        val standAnim = standEmpty
        for (d in g.decor) {
            if (d.z < 1f || d.z > VroumGame.Z_FAR + 20f || offRoad(d, s)) continue
            val far = ((VroumGame.Z_FAR + 20f - d.z) / 60f).coerceIn(0f, 1f)
            val x = g.xCenter(d.z) + d.lateral
            when {
                d.special == 1 -> {
                    // de loin, la tribune peinte d'origine ; de près, la tribune vide + son public détaché (même image au repos)
                    val anim = standAnim != null && d.z < VroumCrowd.LOD_FAR
                    val t = if (anim) standAnim else standTex
                    if (t != null) bills.add(Bill(d.z, x, ground(d.z), 11f, t, far, 1f, 1f, 1f, flip = d.lateral > 0f, crowd = if (anim) 1 else 0, seed = d.seed)) }
                d.flag -> { val t = tex["vv_flag"]; bills.add(Bill(d.z, x, ground(d.z), 2.4f, t, 1f, 1f, if (t == null) 0.8f else 1f, if (t == null) 0.2f else 1f)) }
                d.cheer >= 0 -> {
                    // spectateur : sa pose (saut, bras, balancement) est calculée au moment du tracé, voir VroumCrowd
                    val t = cheerTex[d.cheer]
                    if (t != null) bills.add(Bill(d.z, x, ground(d.z), 1.7f, t, 1f, 1f, 1f, 1f, cheer = d))
                    else bills.add(Bill(d.z, x, ground(d.z) + (if (d.arms > 0f) abs(sin(d.arms * 14f)) * 0.5f else 0f), if (d.arms > 0f) 2.0f else 1.7f, null, 1f, 0.85f, 0.7f, 0.5f))
                }
                else -> { val dk = g.theme.decor[d.kind % g.theme.decor.size]; val t = tex["vr_" + dk.first]
                    // nuit : le décor non lumineux est assombri (les lampes, enseignes et lanternes restent vives)
                    val lit = dk.first.startsWith("lamp") || dk.first.startsWith("tk_") || dk.first == "owl_tree" || dk.first.startsWith("hw_") || dk.first.startsWith("cy_")
                    // (et tout le décor prend la lumière du moment)
                    val sp = day.sprite; val lk = if (lit) 0.35f * (1f - day.dark) else 1f; val lb = if (lit) 1f else 0f
                    val lr = if (lit) lb + (min(1f, sp[0]) - 1f) * lk else sp[0]; val lg = if (lit) lb + (min(1f, sp[1]) - 1f) * lk else sp[1]; val lbl = if (lit) lb + (min(1f, sp[2]) - 1f) * lk else sp[2]
                    bills.add(Bill(d.z, x, ground(d.z), dk.second * 3.2f, t, far, if (t == null) 0.19f else lr, if (t == null) 0.48f else lg, if (t == null) 0.21f else lbl, scenery = true)) }
            }
        }
        // ---- LIGNE D'ARRIVÉE (Course) : bande à damier sur la route, arche (deux piliers + bandeau), ballons ; et, au
        //      bout, la route FERMÉE par un mur de pneus et des tribunes (on comprend que c'est la fin).
        if (!g.endless) {
            val fz = g.finishZ
            val half = g.roadHalfFor(g.lanes)
            val ck = checker; val pole = checkerPole
            if (fz > 1.5f && fz < VroumGame.Z_FAR + 20f && ck != null && pole != null) {
                val xc = g.xCenter(fz); val gy = ground(fz)
                // l'arche s'efface en passant au-dessus de la caméra (sinon son damier remplit l'écran une fraction de seconde)
                val fa = ((fz - 2.5f) / 6f).coerceIn(0f, 1f)
                bills.add(Bill(fz, xc, gy + 0.03f, half * 2f, ck, 1f, 1f, 1f, 1f, squash = 0.62f, flat = true))
                val bw = half * 2f + 3.0f
                for (side in intArrayOf(-1, 1)) {
                    val px = xc + side * (half + 0.9f)
                    bills.add(Bill(fz, px, gy, 1.15f, pole, fa, 1f, 1f, 1f))
                    for (i in 0 until 3) { val c = g.rainbow(i * 0.31f + (if (side > 0) 0.5f else 0f))
                        bills.add(Bill(fz - 0.05f, px + (i - 1) * 0.75f, gy + 7.4f + (if (i == 1) 0.7f else 0f) + 0.25f * sin(g.elapsed * 3f + i + side), 1.25f, disc, fa, c.first, c.second, c.third)) }
                }
                bills.add(Bill(fz - 0.02f, xc, gy + 5.05f, bw, null, fa, 1f, 0.78f, 0.12f, squash = 2.5f / bw))      // cadre doré
                bills.add(Bill(fz - 0.03f, xc, gy + 5.25f, bw - 0.4f, ck, fa, 1f, 1f, 1f, squash = 2.1f / ((bw - 0.4f) * ck.aspect)))
            }
            val wz = fz + VroumGame.END_WALL
            if (wz > 1.5f && wz < VroumGame.Z_FAR + 20f) {
                val xw = g.xCenter(wz); val gw = ground(wz)
                val st = standTex; val ty = tex["vv_fin_tyres"]
                val anim = standAnim != null && wz + 0.6f < VroumCrowd.LOD_FAR
                if (st != null) for (i in -1..1) bills.add(Bill(wz + 0.6f, xw + i * 10.4f, gw + 0.5f, 11f, if (anim) standAnim else st, 1f, 1f, 1f, 1f, crowd = if (anim) 2 else 0, seed = 0.37f + 0.21f * i))
                if (ty != null) for (i in -1..1) bills.add(Bill(wz - 1.2f, xw + i * 7.4f, gw, 7.6f, ty, 1f, 1f, 1f, 1f))
                else for (i in -6..6) bills.add(Bill(wz - 1.2f, xw + i * 1.6f, gw, 1.6f, null, 1f, if (i % 2 == 0) 0.92f else 1f, if (i % 2 == 0) 0.2f else 1f, if (i % 2 == 0) 0.2f else 1f, squash = 0.7f))
                // au-dessus des tribunes : une guirlande de fanions (PAS de damier ici : le seul damier, c'est la ligne)
                val top = gw + (if (st != null) 11f * st.aspect + 1.0f else 5f)
                for (i in -8..8) { val c = g.rainbow(i * 0.21f + 0.1f)
                    bills.add(Bill(wz + 0.7f, xw + i * 1.9f, top + 0.35f * kotlin.math.abs(sin(i * 1.3f)) + 0.12f * sin(g.elapsed * 4f + i), 1.15f, null, 1f, c.first, c.second, c.third, rot = 45f)) }
                for (i in 0 until 8) { val c = g.rainbow(i * 0.137f)
                    bills.add(Bill(wz + 0.2f, xw + (i - 3.5f) * 3.1f, gw + 6.4f + 0.9f * sin(g.elapsed * 2.2f + i * 1.7f) + (i % 2) * 1.1f, 1.5f, disc, 1f, c.first, c.second, c.third)) }
            }
        }
        for (p in g.picks) {
            if (p.z < 1f || p.z > VroumGame.Z_FAR) continue
            val x = g.xCenter(p.z) + g.laneX(p.lane) + (if (p.magnet) p.mx * VroumGame.LANE_M else 0f)
            val gy = ground(p.z)
            when (p.type) {
                VItem.ITEMBOX -> {
                    // boîte à objet : cube « ? » qui flotte et se balance, halo arc-en-ciel
                    val (hr, hg, hb) = g.rainbow(p.t * 0.8f + p.z * 0.01f)
                    val bob = 0.7f + 0.25f * sin(p.t * 4f)
                    bills.add(Bill(p.z + 0.01f, x, gy, 3.6f + 0.4f * sin(p.t * 6f), disc, 0.45f, hr, hg, hb, squash = 0.6f, flat = true))
                    bills.add(Bill(p.z + 0.005f, x, gy + bob - 0.5f, 3.0f, disc, 0.35f, hr, hg, hb))
                    val t = tex["vv_itembox"]
                    bills.add(Bill(p.z - 0.01f, x, gy + bob, 2.0f, t, 1f, if (t == null) hr else 1f, if (t == null) hg else 1f, if (t == null) hb else 1f, rot = sin(p.t * 3f) * 10f))
                }
                VItem.RAMP -> {
                    // RESSORT du circuit (ou bulle-trampoline) : il se balance doucement, se TASSE quand on roule dessus puis
                    // se détend en oscillant ; halo doré au sol et chevron qui sautille au-dessus tant qu'il n'a pas servi
                    val pulse = 0.5f + 0.5f * sin(p.t * 9f)
                    val name = vroumSpringTex(g.theme)
                    val t = tex[name] ?: tex[g.theme.rampTex] ?: tex["vv_wk_ramp"]
                    val sq = if (p.used) 1f + 0.55f * kotlin.math.exp(-5.5f * p.t) * cos(24f * p.t + 3.1416f) else 1f + 0.035f * sin(p.t * 5f)
                    if (!p.used) bills.add(Bill(p.z + 0.02f, x, gy, 3.8f, disc, 0.35f + 0.2f * pulse, 1f, 0.85f, 0.2f, squash = 1.1f, flat = true))
                    if (name.contains("bubble")) bills.add(Bill(p.z, x, gy + 0.15f + 0.12f * pulse, 2.5f, t, 0.9f, 1f, 1f, 1f, squash = (1f - 0.08f * pulse) * sq))
                    else bills.add(Bill(p.z, x, gy, 2.7f, t, 1f, 1f, if (t == null) 0.8f else 1f, if (t == null) 0.1f else 1f, squash = (if (t == null) 0.4f else 1f) * sq))
                    if (!p.used) for (i in -1..1) bills.add(Bill(p.z - 0.02f, x + i * 0.32f, gy + 3.3f + 0.45f * pulse + kotlin.math.abs(i) * 0.32f, 0.44f, disc, 0.95f, 1f, 0.9f, 0.3f))
                }
                VItem.HOLE -> {
                    // nid-de-poule / lave / glace (texture du thème) : décalque au sol + anneau rouge, à SAUTER
                    val pulse = 0.5f + 0.5f * sin(g.elapsed * 6f + p.z)
                    bills.add(Bill(p.z + 0.01f, x, gy, 3.8f + 0.4f * pulse, ring, 0.4f + 0.3f * pulse, 1f, 0.2f, 0.15f, squash = 0.9f, flat = true))
                    bills.add(Bill(p.z, x, gy, 2.7f, tex[g.theme.holeTex] ?: tex["vv_hole"], 1f, 1f, 1f, 1f, squash = 0.9f, flat = true))
                    if (abs(p.lane - g.lane) <= 1) beacon(p.z, x, gy + 0.9f, g.timeTo(p))
                }
                VItem.LOG -> {
                    // tronc / congère / chat / rocher (texture du thème) : halo rouge + billboard, à SAUTER.
                    // Les « crossers » (chat de Tokyo, rocher du Volcan) traversent la route : x continu sur fLane.
                    val lx = if (p.fDir != 0) g.xCenter(p.z) + (p.fLane - (g.lanes - 1) / 2f) * VroumGame.LANE_M else x
                    val pulse = 0.5f + 0.5f * sin(g.elapsed * 6f + p.z)
                    bills.add(Bill(p.z + 0.02f, lx, gy, 4.0f + 0.5f * pulse, disc, 0.3f + 0.2f * pulse, 1f, 0.15f, 0.1f, squash = 0.9f, flat = true))
                    bills.add(Bill(p.z, lx, gy, 2.9f, disc, 0.4f, 0f, 0f, 0f, squash = 0.7f, flat = true))
                    // ce qui TRAVERSE (chat, rocher, crabe, vache, dinosaure…) : sprite du circuit, tiré selon la variante
                    val cname = if (p.fDir != 0 && g.theme.crossers.isNotEmpty()) g.theme.crossers[p.variant % g.theme.crossers.size] else ""
                    val t = (if (cname.isNotEmpty()) tex[cname] else null) ?: tex[g.theme.logTex] ?: tex["vv_log"]
                    // rochers et buissons ROULENT ; les animaux trottinent (le sprite regarde à droite : miroir s'il va à gauche)
                    val rolling = cname.contains("rock") || cname.contains("tumble")
                    val animal = cname.isNotEmpty() && !rolling
                    val rot = if (rolling) -p.fDir * 16f * sin(g.elapsed * 13f) else 0f
                    val hop = if (rolling) 0.35f * abs(sin(g.elapsed * 13f)) else if (animal) 0.16f * abs(sin(g.elapsed * 11f + p.z)) else 0f
                    val sq = if (t == null) 0.35f else if (animal) 1f + 0.05f * sin(g.elapsed * 14f) else 1f
                    val (lr, lg, lb) = if (t == null) Triple(0.45f, 0.3f, 0.2f) else if (cname == "vr_rock") Triple(0.85f, 0.55f, 0.48f) else Triple(1f, 1f, 1f)
                    bills.add(Bill(p.z - 0.01f, lx, gy + hop, if (rolling) 2.4f else 2.9f, t, 1f, lr, lg, lb, squash = sq, rot = rot, flip = animal && p.fDir < 0 && cname != "vv_tk_cat"))
                    if (abs(p.lane - g.lane) <= 1) beacon(p.z, lx, gy + 2.6f, g.timeTo(p))
                }
                VItem.PUDDLE -> {
                    // piège : anneau rouge qui pulse autour de la flaque
                    val pulse = 0.5f + 0.5f * sin(g.elapsed * 6f + p.z)
                    bills.add(Bill(p.z + 0.01f, x, gy, 3.6f + 0.4f * pulse, ring, 0.35f + 0.25f * pulse, 1f, 0.2f, 0.15f, squash = 0.9f, flat = true))
                    bills.add(Bill(p.z, x, gy, 2.6f, tex["vv_puddle"], 1f, 1f, 1f, 1f, squash = 0.9f, flat = true))
                    if (abs(p.lane - g.lane) <= 1) beacon(p.z, x, gy + 0.9f, g.timeTo(p))
                }
                VItem.TURBO -> { val pulse = 0.85f + 0.15f * sin(p.t * 8f)
                    bills.add(Bill(p.z + 0.01f, x, gy, 3.4f * pulse, disc, 0.35f, 0.3f, 0.85f, 1f, squash = 1.2f, flat = true))
                    bills.add(Bill(p.z, x, gy, 2.4f * pulse, tex["vv_turbo"], 1f, 1f, 1f, 1f, squash = 1.2f, flat = true)) }
                VItem.PASSENGER -> { val hop = abs(sin(p.t * 6f)) * 0.35f
                    val t = tex["vv_" + PASSENGER_KEYS[p.variant % PASSENGER_KEYS.size]]
                    bills.add(Bill(p.z + 0.01f, x, gy, 2.6f + 0.3f * sin(p.t * 5f), disc, 0.4f, 0.4f, 1f, 0.5f, squash = 0.6f, flat = true))
                    bills.add(Bill(p.z, x, gy + hop, 1.6f, t, 1f, 1f, if (t == null) 0.36f else 1f, if (t == null) 0.64f else 1f)) }
                else -> {
                    val bob = 0.35f + 0.18f * sin(p.t * 5f)
                    val sz = if (p.type == VItem.STAR) 2.2f else if (p.type == VItem.CANNON || p.type == VItem.SUPERBOOST) 2.2f else 1.5f
                    val tn = when (p.type) { VItem.FUEL -> "vv_fuel"; VItem.STAR -> "vv_star"; VItem.ACORN -> g.theme.picks[0]; VItem.MUSHROOM -> g.theme.picks[1]
                                             VItem.CANNON -> "vv_cannon"; VItem.SUPERBOOST -> "vv_superboost"; else -> g.theme.picks[2] }
                    val t = tex[tn]
                    // BONUS : halo VERT/doré qui pulse au sol (à l'opposé du rouge des obstacles) ; super boost : arc-en-ciel + étincelles
                    val glow = 0.5f + 0.5f * sin(p.t * 5f)
                    val (gr, gg, gb) = when (p.type) { VItem.FUEL -> Triple(0.3f, 1f, 0.4f); VItem.STAR -> Triple(1f, 0.85f, 0.3f); VItem.CANNON -> Triple(0.3f, 0.85f, 1f)
                                                       VItem.SUPERBOOST -> g.rainbow(p.t * 1.5f); else -> Triple(0.45f, 1f, 0.45f) }
                    if (p.type == VItem.SUPERBOOST) for (k in 0 until 6) { val a = p.t * 3f + k * 1.05f; val (sr, sg, sb) = g.rainbow(p.t + k * 0.17f)
                        bills.add(Bill(p.z + 0.02f, x + cos(a) * 1.4f, gy + bob + 0.9f + sin(a * 1.3f) * 0.7f, 0.35f, disc, 0.9f, sr, sg, sb)) }
                    bills.add(Bill(p.z + 0.01f, x, gy, sz * (1.6f + 0.25f * glow), disc, 0.3f + 0.2f * glow, gr, gg, gb, squash = 0.6f, flat = true))
                    bills.add(Bill(p.z, x, gy, sz * 0.9f, disc, 0.3f, 0f, 0f, 0f, squash = 0.5f, flat = true))
                    if (p.type == VItem.STAR) bills.add(Bill(p.z + 0.01f, x, gy + bob - 0.3f, sz * 1.5f, disc, 0.35f + 0.15f * sin(p.t * 10f), 1f, 0.82f, 0.3f))
                    if (p.type == VItem.CANNON) bills.add(Bill(p.z + 0.01f, x, gy + bob - 0.3f, sz * 1.4f, disc, 0.35f + 0.15f * sin(p.t * 10f), 0.3f, 0.85f, 1f))
                    val (cr, cg, cb) = if (t != null) Triple(1f, 1f, 1f) else when (p.type) { VItem.FUEL -> Triple(1f, 0.25f, 0.25f); VItem.CANNON -> Triple(0.45f, 0.5f, 0.6f); else -> Triple(1f, 0.82f, 0.3f) }
                    bills.add(Bill(p.z - 0.01f, x, gy + bob, sz, t, 1f, cr, cg, cb))
                }
            }
        }
        for (e in g.enemies) {
            if (e.z < 1.2f || e.z > VroumGame.Z_FAR) continue
            val x = g.xCenter(e.z) + (if (e.rival) g.laneXf(e.fx) else g.laneX(e.lane)) + e.flyX
            val gy = ground(e.z)
            val t = when {
                e.rival -> tex["vr_" + VEHICLES[e.veh].key]
                e.boulder -> tex["vv_jg_boulder"] ?: tex["vr_rock"]
                e.oncoming -> tex["vr_" + ONCOMING_KEYS[e.kind]] ?: tex["vr_" + ENEMY_KEYS[e.kind]]
                else -> tex["vr_" + ENEMY_KEYS[e.kind]]
            }
            val w = if (e.boulder) 3.0f else if (e.heavy) 3.1f else if (e.rival) (if (e.racer?.boss == true) 2.9f else 2.15f) else 2.7f
            if (e.crushed >= 0f) {
                // écrasée en sautant dessus : elle s'aplatit
                val k = (e.crushed / 0.55f).coerceIn(0f, 1f)
                bills.add(Bill(e.z, x, gy, w * (1f + 0.35f * k), t, 1f - k * 0.8f, 0.5f, 0.5f, 0.55f, squash = (1f - 0.8f * k).coerceAtLeast(0.15f)))
            } else if (e.fly >= 0f) {
                // TAKEDOWN : elle s'envole en tournoyant puis s'efface
                val a = (1f - (e.fly - 0.85f).coerceAtLeast(0f) / 0.4f).coerceIn(0f, 1f)
                bills.add(Bill(e.z + 0.02f, x, gy, w * 0.9f, disc, 0.35f * a, 0f, 0f, 0f, squash = 0.9f, flat = true))
                bills.add(Bill(e.z, x, gy + e.flyY, w, t, a, 1f, 0.85f, 0.75f, rot = e.spin))
            } else {
                // Langage visuel : ROUGE qui pulse = danger (en face, camion sans boost, rocher) ; anneau DORÉ = cible à percuter
                val powered = g.boostLevel > 0 || g.giant > 0
                val danger = e.oncoming || e.boulder || (e.heavy && !powered)
                val pulse = 0.5f + 0.5f * sin(g.elapsed * (if (e.oncoming) 11f else 6f) + e.z)
                val alpha = if (e.ghost) 0.40f + 0.12f * sin(g.elapsed * 5f + e.z) else 1f
                if (e.ghost) bills.add(Bill(e.z + 0.02f, x, gy, 3.6f, disc, 0.28f, 0.5f, 0.85f, 1f, squash = 0.9f, flat = true))
                else if (danger) {
                    // halo rouge cerné d'un anneau sombre : il se détache aussi sur les routes rouges/orangées (volcan, désert)
                    bills.add(Bill(e.z + 0.025f, x, gy, 5.4f + 0.6f * pulse, ring, 0.45f, 0.12f, 0.02f, 0.04f, squash = 0.9f, flat = true))
                    bills.add(Bill(e.z + 0.02f, x, gy, 4.4f + 0.6f * pulse, disc, 0.40f + 0.2f * pulse, 1f, 0.12f, 0.08f, squash = 0.9f, flat = true))
                    if (abs(e.lane - g.lane) <= 1 + (g.coveredLanes().last - g.coveredLanes().first)) beacon(e.z, x, gy + w * 0.95f, g.timeTo(e))
                }
                else if (!e.rival) bills.add(Bill(e.z + 0.02f, x, gy, 3.5f + 0.3f * pulse, ring, 0.40f + 0.25f * pulse, 1f, 0.85f, 0.2f, squash = 0.9f, flat = true))
                bills.add(Bill(e.z, x, gy, w, disc, 0.45f * alpha, 0f, 0f, 0f, squash = 0.9f, flat = true))
                if (e.oncoming) {
                    // phares : nappe de lumière au sol devant elle + deux points lumineux
                    bills.add(Bill(e.z - 5f, x, gy, 4.0f, disc, 0.30f, 1f, 0.96f, 0.7f, stretch = 2f, flat = true))
                    for (sd in listOf(-1f, 1f)) bills.add(Bill(e.z - 0.03f, x + sd * w * 0.27f, gy + w * 0.22f, 0.6f, disc, 0.95f, 1f, 1f, 0.8f))
                }
                val wob = if (e.rival && e.stun > 0f) sin(g.elapsed * 30f) * 9f else if (e.boulder) 16f * sin(g.elapsed * 13f + e.z) else 0f
                val hop = if (e.boulder) 0.4f * abs(sin(g.elapsed * 13f + e.z)) else 0f
                val (cr, cg, cb) = if (e.ghost) Triple(0.6f, 0.9f, 1f) else Triple(1f, 1f, 1f)
                bills.add(Bill(e.z - 0.01f, x, gy + hop, w, t, alpha, cr, cg, cb, rot = wob))
                if (e.rival) {
                    // marqueur au-dessus du rival : pastille orange ; « ! » rouge clignotant quand il va nous serrer ; cible rouge = REVANCHE
                    val my = gy + w * 1.2f + 0.15f * sin(g.elapsed * 6f)
                    if (e.warn > 0f) bills.add(Bill(e.z - 0.02f, x, my, 1.5f, disc, if ((g.elapsed * 12f).toInt() % 2 == 0) 1f else 0.3f, 1f, 0.12f, 0.08f))
                    else if (e.revenge) { bills.add(Bill(e.z - 0.02f, x, my, 1.3f, ring, 0.95f, 1f, 0.2f, 0.15f)); bills.add(Bill(e.z - 0.03f, x, my + 0.42f, 0.42f, disc, 1f, 1f, 0.2f, 0.15f)) }
                    else bills.add(Bill(e.z - 0.02f, x, my, 0.5f, disc, 0.9f, 1f, 0.6f, 0.1f))
                    // champion de la coupe : auréole dorée
                    if (e.racer?.boss == true) { bills.add(Bill(e.z - 0.04f, x, my + 0.5f, 1.9f, ring, 1f, 1f, 0.85f, 0.2f)); bills.add(Bill(e.z - 0.05f, x, my + 1.05f, 0.7f, disc, 1f, 1f, 0.85f, 0.2f)) }
                }
            }
        }
        // GRAND ÉVÉNEMENT : le géant (profil tourné vers la droite, retourné s'il passe dans l'autre sens) et son ombre sur la route
        g.setDef?.let { def ->
            if (g.setT >= 0f && def.kind != 3) {
                val u = g.setT / g.setDur
                val a = min(1f, min(u, 1f - u) * 9f)
                val sx = g.xCenter(g.setZ) + g.setX; val gy = ground(g.setZ)
                val t = tex[def.tex]
                if (abs(g.setX) < g.roadHalfAt(g.dist + g.setZ) + def.width * 0.5f) bills.add(Bill(g.setZ + 0.03f, sx, gy, def.width * 0.9f, disc, 0.30f * a, 0f, 0f, 0f, squash = 0.5f, flat = true))
                val tilt = when (def.kind) { 1 -> g.setDir * (0.5f - u) * -70f; 2 -> sin(g.setT * 7f) * 3f; else -> sin(g.setT * 2.2f) * 2.5f }
                bills.add(Bill(g.setZ, sx, gy + g.setY, def.width, t, a, 1f, if (t == null) 0.8f else 1f, if (t == null) 0.3f else 1f, rot = tilt, flip = g.setDir < 0))
            }
            // pluie : disque rouge sur la voie visée, anneau qui se resserre, et le projectile qui tombe du ciel
            for (b in g.bombs) {
                if (b.z < 1.5f || b.z > VroumGame.Z_FAR) continue
                val k = (b.t / VBomb.FALL).coerceIn(0f, 1f)
                val x = g.xCenter(b.z) + g.laneX(b.lane.coerceIn(0, g.lanes - 1)); val gy = ground(b.z)
                val pulse = 0.5f + 0.5f * sin(g.elapsed * 14f)
                bills.add(Bill(b.z + 0.03f, x, gy, 3.4f, disc, 0.35f + 0.3f * pulse, 1f, 0.1f, 0.06f, squash = 0.9f, flat = true))
                bills.add(Bill(b.z + 0.02f, x, gy, 6.5f - 3.6f * k, ring, 0.9f, 1f, 0.25f, 0.15f, squash = 0.9f, flat = true))
                val py = gy + (1f - k * k) * 30f
                bills.add(Bill(b.z, x, py, 2.6f, disc, 0.45f, def.r, def.g, def.b))
                bills.add(Bill(b.z - 0.01f, x, py + 0.35f, 1.7f, disc, 1f, min(1f, def.r + 0.1f), min(1f, def.g + 0.35f), min(1f, def.b + 0.3f)))
                bills.add(Bill(b.z + 0.01f, x, py + 2.2f, 1.3f, disc, 0.35f, def.r, def.g, def.b, stretch = 3f))
            }
        }
        // tirs des canons
        for (sh in g.shots) {
            val x = g.xCenter(sh.z) + g.laneX(sh.lane)
            bills.add(Bill(sh.z, x, ground(sh.z) + 0.6f, 0.9f, null, 0.9f, 1f, 0.95f, 0.4f, squash = 0.5f))
            bills.add(Bill(sh.z + 0.01f, x, ground(sh.z) + 0.35f, 1.6f, null, 0.35f, 1f, 0.6f, 0.2f, squash = 0.8f))
        }
        // onde de choc d'atterrissage : deux ANNEAUX fins qui s'élargissent (décalque au sol) + voile de poussière
        if (g.blastT > 0f) {
            val k = 1f - g.blastT / 0.5f
            val x = g.xCenter(VroumGame.PLAYER_Z) + g.lx * VroumGame.LANE_M
            val gy = ground(VroumGame.PLAYER_Z)
            bills.add(Bill(VroumGame.PLAYER_Z, x, gy, 3f + 24f * k, ring, 0.8f * (1f - k), 1f, 1f, 1f, squash = 0.9f, flat = true))
            bills.add(Bill(VroumGame.PLAYER_Z + 0.02f, x, gy, 1.5f + 15f * (k * k), ring, 0.6f * (1f - k), 1f, 0.9f, 0.6f, squash = 0.9f, flat = true))
            bills.add(Bill(VroumGame.PLAYER_Z + 0.03f, x, gy, 4f + 10f * k, disc, 0.25f * (1f - k), 0.75f, 0.62f, 0.45f, squash = 0.9f, flat = true))
        }
        // REPÈRES DE REBOND : pendant un saut, une flèche dorée sautille au-dessus de ce sur quoi on peut retomber
        if (g.jumping) for (e in g.enemies) {
            if (!e.alive || e.ghost || e.lane !in g.coveredLanes() || e.z < VroumGame.PLAYER_Z + 1f || e.z > VroumGame.PLAYER_Z + 70f) continue
            val x = g.xCenter(e.z) + (if (e.rival) g.laneXf(e.fx) else g.laneX(e.lane))
            val y = ground(e.z) + 3.6f + 0.35f * sin(g.elapsed * 12f)
            // (chevron pointe en bas, fait de cinq pastilles)
            for (i in -2..2) bills.add(Bill(e.z - 0.04f, x + i * 0.34f, y + kotlin.math.abs(i) * 0.34f, 0.46f, disc, 0.95f, 1f, 0.85f, 0.2f))
            bills.add(Bill(e.z + 0.02f, x, ground(e.z), 4.2f, ring, 0.7f, 1f, 0.9f, 0.3f, squash = 0.9f, flat = true))
        }
        // rayon LASER : segments lumineux posés le long de notre voie, loin devant
        if (g.weapon == VWeapon.LASER) {
            val cover = g.coveredLanes(); val cl = (cover.first + cover.last) / 2f
            val wv = 0.8f + 0.2f * sin(g.elapsed * 40f)
            var zz = VroumGame.PLAYER_Z + 4f
            while (zz < VroumGame.PLAYER_Z + 170f) {
                val x = g.xCenter(zz) + g.laneXf(cl); val gy = ground(zz) + 0.9f
                bills.add(Bill(zz, x, gy, 1.5f * wv, null, 0.30f, 0.3f, 0.85f, 1f, stretch = 4.4f / wv, flat = true))
                bills.add(Bill(zz - 0.01f, x, gy + 0.02f, 0.45f, null, 0.95f, 0.9f, 1f, 1f, stretch = 14.5f, flat = true))
                zz += 10f
            }
        }
        // BOMBE lancée : elle file devant en cloche avant d'exploser
        if (g.weapon == VWeapon.BOMB) {
            val k = (1f - g.weaponT / VWeapon.BOMB.dur).coerceIn(0f, 1f)
            val bz = VroumGame.PLAYER_Z + 4f + 55f * k
            bills.add(Bill(bz, g.xCenter(bz) + g.lx * VroumGame.LANE_M, ground(bz) + 1f + sin(k * 3.1416f) * 7f, 1.8f, tex["vv_bomb"], 1f, 1f, 1f, 1f, rot = k * 540f))
        }
        // fantôme du meilleur temps (Course) : le même bolide en spectre bleuté semi-transparent
        if (g.ghostD != null) {
            val gz = g.ghostDist() - s + VroumGame.PLAYER_Z
            if (gz > 1.5f && gz < VroumGame.Z_FAR) {
                val gx = g.xCenter(gz) + g.laneX(g.ghostLane().coerceIn(0, g.lanes - 1))
                val gkey = VEHICLES.getOrNull(g.ghostVeh)?.key
                val gt = if (gkey != null) tex["vr_$gkey"] else null
                val gy2 = ground(gz)
                bills.add(Bill(gz, gx, gy2, 2.15f, disc, 0.22f, 0.2f, 0.4f, 0.8f, squash = 0.9f, flat = true))
                bills.add(Bill(gz - 0.015f, gx, gy2 + 0.06f + sin(g.elapsed * 4f) * 0.05f, 2.15f, gt, 0.45f, 0.6f, 0.85f, 1f))
            }
        }
        // joueur
        run {
            val z = VroumGame.PLAYER_Z
            val cover = g.coveredLanes()
            val jf = g.jumpFrac
            // squash & stretch : écrasé au décollage / à l'atterrissage, étiré en l'air
            var sq = 1f; var wf = 1f
            if (g.jumping) { val jt = g.jumpT / g.JUMP_DUR; sq = if (jt < 0.15f) 0.85f + jt * 2f else 1f + 0.18f * jf; wf = 2f - sq }
            else if (g.landedT > 0f) { val lt = g.landedT / 0.25f; sq = 0.72f + 0.28f * (1f - lt); wf = 1.25f - 0.25f * (1f - lt) }
            val pw = 2.15f * (cover.last - cover.first + 1) * wf
            val x = g.xCenter(z) + g.lx * VroumGame.LANE_M
            val gy = ground(z)
            val lift = g.lift
            val vkey = VEHICLES[g.vehicle].key
            val walker = vkey in WALKER_KEYS                  // lion, t-rex, ours : foulée (jambes)
            val flyer = vkey == "dragon"                      // dragon : battement d'ailes
            val hover = vkey == "rocket"                      // fusée : flotte
            val moving = !g.jumping && g.mps > 1f
            val sf = g.speedFactor.coerceAtLeast(0.4f)
            // phase d'animation : avance avec la distance parcourue (les pas suivent la vitesse réelle)
            val ph = g.dist * (if (walker) 1.35f else if (flyer) 0.9f else 4f)
            val bob = when {
                hover -> 0.25f + sin(g.elapsed * 3f) * 0.10f
                !moving -> 0f
                walker -> abs(sin(ph)) * 0.14f
                flyer -> sin(ph * 0.5f) * 0.12f + 0.12f
                else -> abs(sin(ph)) * 0.025f + sin(g.elapsed * 47f) * 0.008f   // suspension + vibration moteur
            }
            // inclinaison : changement de file (lean) + tangage du galop
            val lean = -g.leanDeg * 0.9f + (if (walker && moving) sin(ph * 2f) * 2.2f else 0f)
            bills.add(Bill(z, x, gy, pw * (1f - 0.3f * jf), disc, 0.5f, 0f, 0f, 0f, squash = 0.9f, flat = true))
            val blink = g.invuln <= 0f || ((g.invuln * 14f).toInt() % 2 == 0)
            if (blink) {
                val key = VEHICLES[g.vehicle].key
                val cannonTex = if (g.cannonT > 0f) tex["me_cannon"] ?: tex["vr_${key}_cannon"] else null
                val vt = cannonTex ?: tex["me"] ?: tex["vr_$key"]
                val (cr, cg, cb) = if (vt == null) VEHICLE_RGB[g.vehicle % VEHICLE_RGB.size] else Triple(1f, 1f, 1f)
                // nuit : phares (nappe lumineuse au sol devant le bolide)
                val beam = max(day.dark, g.road.dark(s + z))
                if (beam > 0.02f) bills.add(Bill(z + 5.5f, x, gy, 5.2f, disc, 0.32f * beam, 1f, 0.95f, 0.72f, squash = 1f, stretch = 2.4f, flat = true))
                if (g.giant > 0) {
                    // halo doré ROND (texture disque) : sans texture c'était un carré plein visible autour du sprite
                    val pulse = 0.35f + 0.2f * sin(g.elapsed * 12f)
                    bills.add(Bill(z + 0.02f, x, gy + lift - pw * 0.25f, pw * 1.7f, disc, pulse, 1f, 0.82f, 0.3f, squash = 1f))
                }
                val by = gy + lift + bob
                val stride = if (moving) sin(ph) else 0f
                // VRILLE : le sprite entier pivote autour de son axe vertical (largeur en cosinus), deux tours
                val spin = if (g.flipT >= 0f) abs(cos(g.flipT / VroumGame.FLIP_DUR * 2f * 3.1416f * 2f)).coerceAtLeast(0.07f) else 1f
                when {
                    spin < 1f -> bills.add(Bill(z - 0.02f, x, by, pw * spin, vt, 1f, cr, cg, cb, squash = sq / spin, rot = lean))
                    walker -> {
                        // jambes (bas du sprite) cisaillées en opposition de phase : la jambe gauche avance quand la droite recule
                        // (les deux pièces se chevauchent au centre pour ne jamais laisser de fente à l'entrejambe)
                        val legH = 0.34f
                        val amp = pw * 0.06f * stride
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0f, fx1 = 0.6f, fy0 = 0f, fy1 = legH, shBot = amp))
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0.4f, fx1 = 1f, fy0 = 0f, fy1 = legH, shBot = -amp))
                        // corps : léger tangage (le haut se penche dans le sens de la foulée)
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0f, fx1 = 1f, fy0 = legH, fy1 = 1f, shTop = pw * 0.03f * sin(ph * 2f)))
                    }
                    flyer -> {
                        // ailes : les bords extérieurs montent/descendent (cisaillement vertical), le corps reste en place
                        val flap = sin(g.elapsed * 9f) * pw * 0.16f
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0f, fx1 = 0.36f, dyL = flap))
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0.64f, fx1 = 1f, dyR = flap))
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0.36f, fx1 = 0.64f))
                    }
                    hover -> bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean + sin(g.elapsed * 2f) * 2f))
                    else -> {
                        // véhicules à roues : train de roulement (bas) qui encaisse les bosses en roulis, caisse qui suit en amorti
                        val wheelH = 0.30f
                        val roll = if (moving) sin(ph * 0.7f) * pw * 0.012f else 0f
                        bills.add(Bill(z - 0.02f, x, by - bob * 0.6f, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0f, fx1 = 1f, fy0 = 0f, fy1 = wheelH, dyL = roll, dyR = -roll))
                        bills.add(Bill(z - 0.02f, x, by, pw, vt, 1f, cr, cg, cb, squash = sq, rot = lean, fx0 = 0f, fx1 = 1f, fy0 = wheelH, fy1 = 1f, shTop = -g.leanDeg * pw * 0.004f))
                    }
                }
                if (g.cannonT > 0f) {
                    // sprite du bolide AVEC canons si dispo (sinon deux tubes) + lueurs de tir au bout
                    for (side in listOf(-1f, 1f)) {
                        if (cannonTex == null) bills.add(Bill(z - 0.5f, x + side * pw * 0.36f, gy + lift + pw * 0.45f, 0.35f, null, 1f, 0.35f, 0.38f, 0.45f, stretch = 3.5f))
                        bills.add(Bill(z - 0.6f, x + side * pw * 0.40f, gy + lift + pw * 0.62f, 0.55f, disc, 0.6f + 0.4f * sin(g.elapsed * 30f), 1f, 0.9f, 0.4f))
                    }
                }
                if (g.passengerKind >= 0) {
                    val hop = abs(sin(g.elapsed * 9f)) * 0.15f
                    val pt = tex["vv_" + PASSENGER_KEYS[g.passengerKind]]
                    bills.add(Bill(z - 0.05f, x, gy + lift + pw * 0.62f * sq + hop, pw * 0.36f, pt, 1f, 1f, 0.36f, 0.64f))
                }
                // BOUCLIER : bulle bleue autour du bolide ; AIMANT : anneau qui pulse au sol
                if (g.shieldT > 0f) {
                    val a = if (g.shieldT < 3f && (g.shieldT * 8f).toInt() % 2 == 0) 0.25f else 0.6f
                    bills.add(Bill(z - 0.04f, x, gy + lift - pw * 0.2f, pw * 2.0f, ring, a, 0.35f, 0.8f, 1f))
                    bills.add(Bill(z - 0.035f, x, gy + lift - pw * 0.1f, pw * 1.8f, disc, a * 0.3f, 0.35f, 0.8f, 1f))
                }
                if (g.weapon == VWeapon.MAGNET) { val mp = (g.elapsed * 1.6f) % 1f; bills.add(Bill(z + 0.03f, x, gy, 16f * (1f - mp) + 2f, ring, 0.5f * mp, 1f, 0.3f, 0.3f, squash = 0.9f, flat = true)) }
                // flammes de BOOST façon Burnout : deux jets bleus à l'arrière, qui grossissent avec la jauge allongée
                if (g.boosting) for (sd in listOf(-1f, 1f)) {
                    val fl = 0.7f + 0.3f * sin(g.elapsed * 55f + sd)
                    bills.add(Bill(z + 0.6f, x + sd * pw * 0.26f, gy + lift + 0.15f, 0.55f * fl, disc, 0.9f, 0.45f, 0.75f, 1f, stretch = 1f))
                    bills.add(Bill(z + 1.4f, x + sd * pw * 0.26f, gy + lift + 0.1f, 0.5f, null, 0.55f, 0.3f, 0.6f, 1f, squash = 0.5f, stretch = (3f + g.boostSeg) * fl, flat = true))
                }
                if (g.boostLevel > 0) for (i in 0..3) {
                    val (tr, tg, tb) = if (g.boostLevel == 2) g.rainbow(g.elapsed * 2f + i * 0.25f) else Triple(0.29f, 0.88f, 1f)
                    bills.add(Bill(z + 0.5f + i * 0.4f, x + (i - 1.5f) * pw * 0.22f, gy + 0.2f, 0.25f, null, 0.5f, tr, tg, tb, stretch = if (g.boostLevel == 2) 9f else 6f))
                }
                // traînée d'étoiles en l'air (façon Mario Kart)
                if (g.jumping && jf > 0.3f) for (i in 0..2) bills.add(Bill(z + 1.2f + i * 0.9f, x + (i - 1f) * 0.6f, gy + lift * (0.7f - i * 0.15f) + 0.5f, 0.45f, null, 0.6f - i * 0.15f, 1f, 0.9f, 0.3f))
            }
        }
        for (p in g.parts) {
            val a = (p.life / p.maxLife).coerceIn(0f, 1f)
            if (p.streak > 0f) bills.add(Bill(p.z, p.x, p.y, p.size, null, a * 0.7f, p.r, p.g, p.b, stretch = p.streak))
            else bills.add(Bill(p.z, p.x, p.y, p.size, disc, a, p.r, p.g, p.b))
        }
        bills.sortByDescending { it.z }
        // ombres des spectateurs du bord de route : à plat sur le sol, sous tout le reste
        val shadowTex = disc
        begin()
        if (shadowTex != null) {
            for (i in 0 until g.decor.size) { val d = g.decor[i]
                if (d.cheer >= 0 && d.z > 1f && d.z < 170f && !offRoad(d, s) && cheerTex[d.cheer] != null) crowd.shadow(d, g.xCenter(d.z) + d.lateral, ground(d.z), d.z) }
            flush(shadowTex.id); begin()
        }
        var cur: Int = -1
        val crowdAtlas = crowdTex
        for (b in bills) {
            val t = b.tex
            val tid = t?.id ?: white
            if (tid != cur) { if (nVerts > 0) flush(cur); begin(); cur = tid }
            if (b.cheer != null && t != null) crowd.spectator(b.cheer, b.x, b.y, b.z, t.uMax, t.vMax, t.aspect) else billboard(b)
            if (b.crowd != 0 && crowdAtlas != null) {
                // tribune : son public détaché saute par-dessus la tribune vide qu'on vient de tracer
                flush(cur); begin()
                crowd.stand(b.crowd, b.seed, b.x, b.y, b.z, b.w, b.alpha, b.flip, g.xCenter(b.z))
                flush(crowdAtlas.id); begin(); cur = -1
            }
            if (nVerts > MAX_VERTS - 64) { flush(cur); begin() }
        }
        if (nVerts > 0) flush(cur)
    }

    /**
     * BALISE D'ALERTE au-dessus d'un danger qui approche : panneau « ! » rouge bordé de blanc, le même pour tous les dangers
     * (véhicule en face, camion, rocher, tronc, trou, flaque). Elle apparaît ~2,6 s avant l'impact et grandit avec la distance
     * pour rester lisible au loin. [top] = hauteur (m, monde) du haut du danger ; [tti] = secondes avant qu'il n'arrive sur nous.
     */
    private fun beacon(z: Float, x: Float, top: Float, tti: Float) {
        val a = ((2.6f - tti) / 0.5f).coerceIn(0f, 1f)
        if (a <= 0.01f) return
        val g = game
        val s = 1.25f * (1f + max(0f, z - VroumGame.PLAYER_Z) / 70f).coerceAtMost(2.3f)
        val cy = top + s * 0.72f + 0.10f * s * sin(g.elapsed * 9f + z)
        val pulse = 0.85f + 0.15f * sin(g.elapsed * 14f + z)
        bills.add(Bill(z - 0.05f, x, cy, s, null, a, 1f, 1f, 1f, diamond = true))
        bills.add(Bill(z - 0.06f, x, cy, s * 0.74f, null, a, 0.93f * pulse, 0.10f, 0.08f, diamond = true))
        bills.add(Bill(z - 0.07f, x, cy - s * 0.05f, s * 0.10f, null, a, 1f, 1f, 1f, stretch = 2.6f))
        bills.add(Bill(z - 0.07f, x, cy - s * 0.24f, s * 0.12f, disc, a, 1f, 1f, 1f))
    }

    /** Teinte des sprites du jeu : un soupçon de la lumière du moment, et la pénombre des tunnels (jamais au point de les cacher). */
    private var tr = 1f; private var tg = 1f; private var tb = 1f
    private fun tintAt(z: Float) {
        val sp = day.sprite; val nb = if (game.theme.night) 2f else 1f       // (les circuits de nuit gardent leurs sprites vifs)
        tr = 1f + (min(1f, sp[0] * nb) - 1f) * 0.42f; tg = 1f + (min(1f, sp[1] * nb) - 1f) * 0.42f; tb = 1f + (min(1f, sp[2] * nb) - 1f) * 0.42f
        val zw = game.dist + z; val k = game.road.dark(zw)
        if (k > 0f) { val l = game.road.lamp(zw); val lc = scape.b.lamp; val dim = 1f - 0.24f * k * (1f - l)
            tr *= dim * (1f + (lc.r - 1f) * 0.10f * k); tg *= dim * (1f + (lc.g - 1f) * 0.10f * k); tb *= dim * (1f + (lc.b - 1f) * 0.10f * k) }
    }
    private fun billboard(b: Bill) {
        var cr = b.r; var cg = b.g; var cb = b.b
        if (b.tex != null && b.tex !== disc && b.tex !== ring && !b.scenery) { tintAt(b.z); cr *= tr; cg *= tg; cb *= tb }
        if (b.diamond) {
            val h = b.w / 2f
            vert(b.x, b.y - h, b.z, 0f, 0f, cr, cg, cb, b.alpha); vert(b.x + h, b.y, b.z, 0f, 0f, cr, cg, cb, b.alpha); vert(b.x, b.y + h, b.z, 0f, 0f, cr, cg, cb, b.alpha)
            vert(b.x, b.y - h, b.z, 0f, 0f, cr, cg, cb, b.alpha); vert(b.x, b.y + h, b.z, 0f, 0f, cr, cg, cb, b.alpha); vert(b.x - h, b.y, b.z, 0f, 0f, cr, cg, cb, b.alpha)
            return
        }
        val t = b.tex
        val w = b.w
        val h = if (t != null) w * t.aspect * b.squash else w * b.squash
        val hw = w / 2f
        val x0 = b.x - hw; val x1 = b.x + hw
        val uMax = t?.uMax ?: 1f; val vMax = t?.vMax ?: 1f
        if (b.flat) {
            val hd = (if (t == null) h * b.stretch else h) / 2f * 1.6f
            val y = b.y + 0.04f
            val z0 = b.z - hd; val z1 = b.z + hd
            vert(x0, y, z0, 0f, vMax, cr, cg, cb, b.alpha); vert(x1, y, z0, uMax, vMax, cr, cg, cb, b.alpha); vert(x1, y, z1, uMax, 0f, cr, cg, cb, b.alpha)
            vert(x0, y, z0, 0f, vMax, cr, cg, cb, b.alpha); vert(x1, y, z1, uMax, 0f, cr, cg, cb, b.alpha); vert(x0, y, z1, 0f, 0f, cr, cg, cb, b.alpha)
            return
        }
        val hh = if (t == null) h * b.stretch else h
        val isPiece = b.fx0 != 0f || b.fx1 != 1f || b.fy0 != 0f || b.fy1 != 1f || b.shTop != 0f || b.shBot != 0f || b.dyL != 0f || b.dyR != 0f
        if (b.rot != 0f || isPiece) {
            // morceau du sprite (jambes, ailes…) déformé, puis rotation dans le plan du sprite autour du bas-centre
            val a = Math.toRadians(b.rot.toDouble()); val c = cos(a).toFloat(); val sn = sin(a).toFloat()
            fun rx(dx: Float, dy: Float) = b.x + dx * c - dy * sn
            fun ry(dx: Float, dy: Float) = b.y + dx * sn + dy * c
            val lx = -hw + w * b.fx0; val rxx = -hw + w * b.fx1
            val yb = hh * b.fy0; val yt = hh * b.fy1
            val u0 = uMax * b.fx0; val u1 = uMax * b.fx1
            val vTop = vMax * (1f - b.fy1); val vBot = vMax * (1f - b.fy0)
            // coins : bas-gauche, bas-droit, haut-droit, haut-gauche (cisaillements inclus)
            val blx = lx + b.shBot; val bly = yb + b.dyL
            val brx = rxx + b.shBot; val bry = yb + b.dyR
            val trx = rxx + b.shTop; val tryy = yt + b.dyR
            val tlx = lx + b.shTop; val tly = yt + b.dyL
            vert(rx(blx, bly), ry(blx, bly), b.z, u0, vBot, cr, cg, cb, b.alpha); vert(rx(brx, bry), ry(brx, bry), b.z, u1, vBot, cr, cg, cb, b.alpha); vert(rx(trx, tryy), ry(trx, tryy), b.z, u1, vTop, cr, cg, cb, b.alpha)
            vert(rx(blx, bly), ry(blx, bly), b.z, u0, vBot, cr, cg, cb, b.alpha); vert(rx(trx, tryy), ry(trx, tryy), b.z, u1, vTop, cr, cg, cb, b.alpha); vert(rx(tlx, tly), ry(tlx, tly), b.z, u0, vTop, cr, cg, cb, b.alpha)
            return
        }
        val y0 = b.y; val y1 = b.y + hh
        val ua = if (b.flip) uMax else 0f; val ub = if (b.flip) 0f else uMax
        vert(x0, y0, b.z, ua, vMax, cr, cg, cb, b.alpha); vert(x1, y0, b.z, ub, vMax, cr, cg, cb, b.alpha); vert(x1, y1, b.z, ub, 0f, cr, cg, cb, b.alpha)
        vert(x0, y0, b.z, ua, vMax, cr, cg, cb, b.alpha); vert(x1, y1, b.z, ub, 0f, cr, cg, cb, b.alpha); vert(x0, y1, b.z, ua, 0f, cr, cg, cb, b.alpha)
    }

    // ------------------------------------------------------------ projection
    private val tmp4 = FloatArray(4); private val res4 = FloatArray(4)
    private fun projectNdcY(x: Float, y: Float, z: Float): Float {
        tmp4[0] = x; tmp4[1] = y; tmp4[2] = z; tmp4[3] = 1f
        Matrix.multiplyMV(res4, 0, mvp, 0, tmp4, 0)
        return if (abs(res4[3]) < 1e-5f) 0f else res4[1] / res4[3]
    }
    private fun projectTexts() {
        val s = game.dist
        for (t in game.texts) {
            tmp4[0] = game.xCenter(t.z) + t.x; tmp4[1] = game.groundY(s + t.z) + t.y; tmp4[2] = t.z; tmp4[3] = 1f
            Matrix.multiplyMV(res4, 0, mvp, 0, tmp4, 0)
            if (res4[3] > 1e-4f) {
                t.sx = (res4[0] / res4[3] * 0.5f + 0.5f) * viewW
                t.sy = (0.5f - res4[1] / res4[3] * 0.5f) * viewH
            }
        }
        projectHazards()
    }

    /** Écran (pixels) d'un point du monde dans [hb] à partir de [at] ; false s'il est derrière la caméra. */
    private fun screenPt(x: Float, y: Float, z: Float, out: FloatArray, at: Int): Boolean {
        tmp4[0] = x; tmp4[1] = y; tmp4[2] = z; tmp4[3] = 1f
        Matrix.multiplyMV(res4, 0, mvp, 0, tmp4, 0)
        if (res4[3] <= 1e-4f) return false
        out[at] = (res4[0] / res4[3] * 0.5f + 0.5f) * viewW
        out[at + 1] = (0.5f - res4[1] / res4[3] * 0.5f) * viewH
        return true
    }
    private val hp = FloatArray(4)
    /**
     * Publie pour l'interface les cadres à l'écran des dangers en vue (balise comprise) et la hauteur de l'horizon :
     * les messages de récompense ne se posent jamais dessus (VroumFx).
     */
    private fun projectHazards() {
        val g = game; val s = g.dist
        if (screenPt(g.xCenter(VroumGame.Z_FAR), g.groundY(s + VroumGame.Z_FAR), VroumGame.Z_FAR, hp, 0)) g.horizonSy = hp[1]
        val out = FloatArray(4 * 40); var n = 0
        fun add(x: Float, z: Float, halfW: Float, y0: Float, y1: Float) {
            if (n >= 40 || z < 1.5f || z > VroumGame.Z_FAR) return
            if (!screenPt(x - halfW, y0, z, hp, 0) || !screenPt(x + halfW, y1, z, hp, 2)) return
            val o = n * 4
            out[o] = min(hp[0], hp[2]); out[o + 1] = min(hp[1], hp[3]); out[o + 2] = max(hp[0], hp[2]); out[o + 3] = max(hp[1], hp[3]); n++
        }
        for (e in g.enemies) if (g.isDanger(e)) {
            val w = if (e.boulder) 3.0f else if (e.heavy) 3.1f else 2.7f
            val x = g.xCenter(e.z) + (if (e.rival) g.laneXf(e.fx) else g.laneX(e.lane)) + e.flyX; val gy = g.groundY(s + e.z)
            add(x, e.z, w * 0.6f, gy, gy + w * 0.95f + 2.4f)
        }
        for (p in g.picks) if (g.isHazardPick(p)) {
            val x = g.xCenter(p.z) + (if (p.fDir != 0) (p.fLane - (g.lanes - 1) / 2f) * VroumGame.LANE_M else g.laneX(p.lane)); val gy = g.groundY(s + p.z)
            add(x, p.z, 1.9f, gy, gy + 4.2f)
        }
        for (b in g.bombs) {
            val x = g.xCenter(b.z) + g.laneX(b.lane.coerceIn(0, g.lanes - 1)); val gy = g.groundY(s + b.z)
            val k = (b.t / VBomb.FALL).coerceIn(0f, 1f)
            add(x, b.z, 1.9f, gy, gy + (1f - k * k) * 30f + 3f)     // cible au sol ET projectile qui tombe du ciel
        }
        g.hazardBoxes = if (n == 0) FloatArray(0) else out.copyOf(n * 4)
    }

    // ------------------------------------------------------------ buffer
    internal fun begin() { nVerts = 0 }
    internal fun v(x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float) = vert(x, y, z, u, v, r, g, b, a)
    private fun vert(x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float) {
        if (nVerts >= MAX_VERTS) return
        val a9 = va; val i = nVerts * 9
        a9[i] = x; a9[i + 1] = y; a9[i + 2] = z; a9[i + 3] = u; a9[i + 4] = v; a9[i + 5] = r; a9[i + 6] = g; a9[i + 7] = b; a9[i + 8] = a; nVerts++
    }
    private fun vertNdc(x: Float, y: Float, r: Float, g: Float, b: Float) = vert(x, y, 0f, 0f, 0f, r, g, b, 1f)
    private fun quadNdc(x0: Float, x1: Float, y0: Float, y1: Float, r0: Float, g0: Float, b0: Float, r1: Float, g1: Float, b1: Float) {
        vertNdc(x0, y0, r0, g0, b0); vertNdc(x1, y0, r0, g0, b0); vertNdc(x1, y1, r1, g1, b1)
        vertNdc(x0, y0, r0, g0, b0); vertNdc(x1, y1, r1, g1, b1); vertNdc(x0, y1, r1, g1, b1)
    }
    private fun quad3(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float, r: Float, g: Float, b: Float) {
        vert(x0, y0, z0, 0f, 0f, r, g, b, 1f); vert(x1, y1, z1, 0f, 0f, r, g, b, 1f); vert(x2, y2, z2, 0f, 0f, r, g, b, 1f)
        vert(x0, y0, z0, 0f, 0f, r, g, b, 1f); vert(x2, y2, z2, 0f, 0f, r, g, b, 1f); vert(x3, y3, z3, 0f, 0f, r, g, b, 1f)
    }
    /** Quadrilatère libre dans le plan [z] (coins bas-gauche, bas-droit, haut-droit, haut-gauche), teinte pré-multipliée par le shader. */
    internal fun quad(z: Float, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float,
                      u0: Float, vBot: Float, u1: Float, vTop: Float, r: Float, g: Float, b: Float, a: Float) {
        vert(x0, y0, z, u0, vBot, r, g, b, a); vert(x1, y1, z, u1, vBot, r, g, b, a); vert(x2, y2, z, u1, vTop, r, g, b, a)
        vert(x0, y0, z, u0, vBot, r, g, b, a); vert(x2, y2, z, u1, vTop, r, g, b, a); vert(x3, y3, z, u0, vTop, r, g, b, a)
    }
    /** Décalque à plat sur le sol (texture entière). */
    internal fun quadFlat(x0: Float, x1: Float, y: Float, z0: Float, z1: Float, r: Float, g: Float, b: Float, a: Float) {
        vert(x0, y, z0, 0f, 1f, r, g, b, a); vert(x1, y, z0, 1f, 1f, r, g, b, a); vert(x1, y, z1, 1f, 0f, r, g, b, a)
        vert(x0, y, z0, 0f, 1f, r, g, b, a); vert(x1, y, z1, 1f, 0f, r, g, b, a); vert(x0, y, z1, 0f, 0f, r, g, b, a)
    }
    /** Rectangle uni translucide en coordonnées d'écran. */
    private fun quadA(x0: Float, x1: Float, y0: Float, y1: Float, r: Float, g: Float, b: Float, a: Float) {
        vert(x0, y0, 0f, 0f, 0f, r, g, b, a); vert(x1, y0, 0f, 0f, 0f, r, g, b, a); vert(x1, y1, 0f, 0f, 0f, r, g, b, a)
        vert(x0, y0, 0f, 0f, 0f, r, g, b, a); vert(x1, y1, 0f, 0f, 0f, r, g, b, a); vert(x0, y1, 0f, 0f, 0f, r, g, b, a)
    }
    /** Lueur ronde dans le ciel ([h] = demi-hauteur ; texture disque). */
    private fun glowNdc(x: Float, y: Float, h: Float, r: Float, g: Float, b: Float, a: Float) {
        val w = h / aspectRatio
        vert(x - w, y - h, 0f, 0f, 1f, r, g, b, a); vert(x + w, y - h, 0f, 1f, 1f, r, g, b, a); vert(x + w, y + h, 0f, 1f, 0f, r, g, b, a)
        vert(x - w, y - h, 0f, 0f, 1f, r, g, b, a); vert(x + w, y + h, 0f, 1f, 0f, r, g, b, a); vert(x - w, y + h, 0f, 0f, 0f, r, g, b, a)
    }
    internal fun flush(texId: Int) {
        if (nVerts == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        val stride = 9 * 4
        fb.clear(); fb.put(va, 0, nVerts * 9)
        fb.position(0); GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, fb)
        fb.position(3); GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, stride, fb)
        fb.position(5); GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, stride, fb)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, nVerts)
        nVerts = 0
    }

    // ------------------------------------------------------------ GL utils
    private fun buildProgram(): Int {
        val vs = """
            uniform mat4 uMVP; uniform vec3 uEye; uniform vec4 uTun;
            attribute vec3 aPos; attribute vec2 aUV; attribute vec4 aCol;
            varying vec2 vUV; varying vec4 vCol; varying float vDist; varying vec2 vTun;
            void main() {
                gl_Position = uMVP * vec4(aPos, 1.0); vUV = aUV; vCol = aCol; vDist = length(aPos - uEye);
                // dans le tunnel : 0 aux portails, 1 passé la zone où le jour entre ; et la position entre deux lampes
                vTun = vec2(clamp(min(aPos.z - uTun.x, uTun.y - aPos.z) / 22.0, 0.0, 1.0), (aPos.z + uTun.z) / 20.0);
            }
        """.trimIndent()
        val fs = """
            precision mediump float;
            uniform sampler2D uTex; uniform float uFog; uniform vec3 uFogColor; uniform float uFogA; uniform float uFogB;
            uniform vec3 uDay; uniform vec3 uDeep; uniform vec3 uLamp; uniform float uTunLit;
            varying vec2 vUV; varying vec4 vCol; varying float vDist; varying vec2 vTun;
            void main() {
                // texture pré-multipliée x teinte (rgb*a) : sortie pré-multipliée pour le blending (1, 1-a)
                vec4 t = texture2D(uTex, vUV);
                float a = t.a * vCol.a;
                if (a < 0.03) discard;
                // lumière : le jour dehors, la pénombre et les lampes dedans
                float g = 1.0 - abs(fract(vTun.y) - 0.5) * 2.0;
                vec3 light = mix(uDay, uDeep + uLamp * (g * g), vTun.x * uTunLit);
                vec3 rgb = t.rgb * vCol.rgb * light * vCol.a;
                float f = clamp((vDist - uFogA) / uFogB, 0.0, 1.0) * uFog;
                float fade = 1.0 - 0.35 * f;
                vec3 fog = mix(uFogColor, uDeep * 0.34 + uLamp * 0.16, vTun.x);
                gl_FragColor = vec4(mix(rgb, fog * a, f) * fade, a * fade);
            }
        """.trimIndent()
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f); GLES20.glLinkProgram(p)
        return p
    }
    private fun compile(type: Int, src: String): Int { val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s); return s }
    /** Anneau fin à bords doux (onde de choc). */
    private fun makeSoftRing(): Int {
        val n = 128
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x + 0.5f) / n - 0.5f; val dy = (y + 0.5f) / n - 0.5f
            val d = kotlin.math.sqrt(dx * dx + dy * dy) * 2f
            val a = (1f - abs(d - 0.82f) / 0.16f).coerceIn(0f, 1f)
            val aa = (a * a * 255f).toInt()
            px[y * n + x] = (aa shl 24) or 0xFFFFFF
        }
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }
    /** Disque à bord doux (alpha radial) : ombres portées, particules, halos. */
    private fun makeSoftDisc(): Int {
        val n = 64
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x + 0.5f) / n * 2f - 1f; val dy = (y + 0.5f) / n * 2f - 1f
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            val a = ((1f - d) / 0.45f).coerceIn(0f, 1f)
            val aa = (a * a * (3f - 2f * a) * 255f).toInt()
            px[y * n + x] = (aa shl 24) or 0xFFFFFF
        }
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }
    /** Damier noir et blanc de [cols] × [rows] cases (bandeau et piliers de l'arche d'arrivée, bande sur la route). */
    private fun makeChecker(cols: Int, rows: Int): Int {
        val cell = 16
        val bmp = Bitmap.createBitmap(cols * cell, rows * cell, Bitmap.Config.ARGB_8888)
        val px = IntArray(cols * cell * rows * cell)
        for (y in 0 until rows * cell) for (x in 0 until cols * cell)
            px[y * cols * cell + x] = if (((x / cell) + (y / cell)) % 2 == 0) 0xFFF6F6F6.toInt() else 0xFF17171C.toInt()
        bmp.setPixels(px, 0, cols * cell, 0, 0, cols * cell, rows * cell)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }
    /** Matière carrée de [n] pixels qui se répète (voûtes, collines, eau). */
    internal fun repeatTexture(px: IntArray, n: Int): Int {
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        return ids[0]
    }
    private fun makeWhiteTexture(): Int {
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888); bmp.eraseColor(-1)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        return ids[0]
    }
    private fun loadTexture(name: String, hue: Float = 0f): Tex? {
        val id = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
        if (id == 0) return null
        val opts = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val src = BitmapFactory.decodeResource(ctx.resources, id, opts) ?: return null
        var pot = 64; while (pot < max(src.width, src.height)) pot *= 2
        val padded = Bitmap.createBitmap(pot, pot, Bitmap.Config.ARGB_8888)
        Canvas(padded).drawBitmap(src, 0f, 0f, if (hue == 0f) null else android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(hueMatrix(hue)) })
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, padded, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val t = Tex(ids[0], src.width.toFloat() / pot, src.height.toFloat() / pot, src.height.toFloat() / src.width)
        padded.recycle(); src.recycle()
        return t
    }
}

internal val VEHICLE_RGB = listOf(
    Triple(1f, 0.23f, 0.23f), Triple(0.23f, 0.47f, 0.79f), Triple(0.89f, 0.23f, 0.23f), Triple(1f, 0.82f, 0.31f), Triple(0.31f, 0.58f, 0.31f),
    Triple(0.6f, 0.36f, 1f), Triple(1f, 0.75f, 0.2f), Triple(0.42f, 0.75f, 0.23f), Triple(1f, 0.36f, 0.64f), Triple(1f, 0.54f, 0.24f),
    Triple(0.95f, 0.76f, 0.1f), Triple(0.55f, 0.35f, 0.24f)
)
