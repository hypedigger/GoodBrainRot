package com.goodbrainrot.app.ui.garden

import android.content.Context
import android.opengl.GLES20
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — aperçus VIVANTS du menu : les trois jardins 3D du jeu (Topiaire, Rush, Tranche) tournent en
// même temps, chacun dans la fenêtre de sa carte, avec une vraie partie qui se joue toute seule (pilote
// automatique : coups de cisaille, arrosage, lames qui tranchent ce qui vole).
//
// Une seule surface GL plein écran, DERRIÈRE l'interface Compose : le menu y découpe des fenêtres (fond effacé
// à l'endroit des cartes). Chaque image dessine les trois scènes l'une après l'autre, chacune dans son
// rectangle (viewport + ciseaux) ; la caméra du renderer est sauvegardée / restaurée par scène pour que les
// coupes du pilote (projetées par le jeu) tombent juste. Les parties ne finissent jamais (chrono rechargé)
// et sont muettes (leurs évènements sonores et d'interface sont vidés à chaque image).
// Tout disparaît avec la vue : quand le menu s'en va, la surface GL est détruite (textures et maillages avec).
// ===========================================================================

internal class GardenMenuPreview(ctx: Context, tool: GTool, seedDay: Int) {
    val renderer = GardenRenderer(ctx)
    val view = GardenGlView(ctx, renderer)

    /** Les trois parties (0 Topiaire, 1 Rush, 2 Tranche facile). Outil : celui du joueur s'il coupe franchement,
     *  sinon un outil moyen de sa filière (le coupe-ongles mâchouillerait les pousses ; les outils ultimes
     *  secouent l'écran et rasent tout d'un coup). */
    private val games: Array<GardenGame> = run {
        val t = if (tool.tier in 2..4) tool else toolById(if (tool.electric) 12 else 3)
        arrayOf(GardenGame(GMode.ZEN, t, seedDay), GardenGame(GMode.RUSH, t, seedDay), GardenGame(GMode.SLICE, t, seedDay, easy = true))
            // le jardinier du Rush tient quand même l'outil que le joueur a en main
            .also { it[1].rush?.heldToolId = tool.id }
    }

    /** Fenêtres (pixels de la surface, origine en haut à gauche) : x, y, l, h visibles puis rallonges du viewport
     *  au-dessus et au-dessous (fractions de h : elles déplacent le cadrage) — 6 valeurs par scène.
     *  Écrit par l'interface, lu par le thread GL. */
    @Volatile private var rects = FloatArray(18)
    /** Scène i prête et déjà dessinée au moins une fois : bit i. */
    @Volatile var readyMask = 0; private set
    /** Fond (couleur de saison) avant que la scène ne soit prête. */
    private val waitCol = arrayOf(floatArrayOf(0.93f, 0.84f, 0.86f), floatArrayOf(0.98f, 0.90f, 0.62f), floatArrayOf(0.98f, 0.74f, 0.50f))

    // caméra de chaque scène (œil, cible, champ) : le renderer n'en a qu'une
    private val camS = Array(3) { FloatArray(7) }
    private val camOk = BooleanArray(3)

    // pilote automatique : un geste = des points posés au fil des images entre (x0,y0) et (x1,y1)
    private val pT = FloatArray(3) { -1f }; private val pDur = FloatArray(3)
    private val px0 = FloatArray(3); private val py0 = FloatArray(3); private val px1 = FloatArray(3); private val py1 = FloatArray(3)
    private val pCd = floatArrayOf(1.2f, 0.8f, 1.0f)
    private val waterWait = FloatArray(3)
    /** Points du geste : réserve tournante (le jeu garde au plus 24 points du geste en cours). */
    private val pool = Array(96) { FloatArray(3) }
    private var poolI = 0
    private val pr = FloatArray(2); private val pr2 = FloatArray(2)

    init {
        renderer.onFrame = { r, dt -> frame(r, dt) }
    }

    /** Fenêtre de la scène [i] (pixels de la surface) ; [up] / [down] : rallonges du viewport (fractions de [h]) ;
     *  [zoom] : champ de la caméra multiplié (on recule pour tout voir dans la petite fenêtre). */
    fun setRect(i: Int, x: Float, y: Float, w: Float, h: Float, up: Float, down: Float, zoom: Float) {
        games[i].viewZoom = zoom
        val o = rects; val k = i * 6
        if (o[k] == x && o[k + 1] == y && o[k + 2] == w && o[k + 3] == h && o[k + 4] == up && o[k + 5] == down) return
        val n = o.copyOf()   // (rare : seulement quand la mise en page change)
        n[k] = x; n[k + 1] = y; n[k + 2] = w; n[k + 3] = h; n[k + 4] = up; n[k + 5] = down
        rects = n
    }

    fun onPause() = view.onPause()
    fun onResume() = view.onResume()

    // ------------------------------------------------------------------ image (thread GL)
    private fun frame(r: GardenRenderer, dt: Float) {
        val sw = r.viewW; val sh = r.viewH
        val rc = rects
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        for (i in 0 until 3) {
            val k = i * 6
            val w = rc[k + 2]; val h = rc[k + 3]
            if (w < 4f || h < 4f) continue
            val x = rc[k]; val y = rc[k + 1]
            val ext = rc[k + 4] * h; val extD = rc[k + 5] * h
            // marge : la fenêtre Compose bouge un peu (appui, entrée) — la scène déborde légèrement sous le cadre
            val m = min(w, h) * 0.04f
            val vx = (x - m).toInt(); val vy = (y - ext - m).toInt()
            val vw = (w + 2f * m).toInt(); val vh = (h + ext + extD + 2f * m).toInt()
            GLES20.glViewport(vx, sh - (vy + vh), vw, vh)
            GLES20.glScissor(vx, sh - (y + h + m).toInt(), vw, (h + 2f * m).toInt())
            val c = waitCol[i]
            GLES20.glClearColor(c[0], c[1], c[2], 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            r.viewW = vw; r.viewH = vh
            val g = games[i]
            if (camOk[i]) restoreCam(i, r)
            val ready = sceneReady(g)
            if (ready && camOk[i]) pilot(i, g, r, dt, m, ext + m, w, h)
            // la partie ne finit jamais ; le rythme reste celui du début (Rush, Tranche)
            g.timeLeft = g.DURATION
            if (g.elapsed > 40f && g.mode != GMode.ZEN) g.elapsed = 25f
            g.update(dt, r)
            g.render(r)
            if (ready) { saveCam(i, r); camOk[i] = true; if (readyMask and (1 shl i) == 0) readyMask = readyMask or (1 shl i) }
            // partie muette : sons, textes et évènements d'interface jetés
            g.events.clear(); g.zenUi.clear(); g.rushUi.clear(); g.sliceUi.clear(); g.texts.clear()
        }
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        r.viewW = sw; r.viewH = sh
        GLES20.glViewport(0, 0, sw, sh)
    }

    private fun sceneReady(g: GardenGame): Boolean = when (g.mode) {
        GMode.SLICE -> g.slice?.ready == true
        else -> g.stage?.ready == true
    }

    private fun saveCam(i: Int, r: GardenRenderer) {
        val s = camS[i]
        s[0] = r.eye.x; s[1] = r.eye.y; s[2] = r.eye.z; s[3] = r.target.x; s[4] = r.target.y; s[5] = r.target.z; s[6] = r.fov
    }
    private fun restoreCam(i: Int, r: GardenRenderer) {
        val s = camS[i]
        r.eye.x = s[0]; r.eye.y = s[1]; r.eye.z = s[2]; r.target.x = s[3]; r.target.y = s[4]; r.target.z = s[5]; r.fov = s[6]
        r.setCamera()
    }

    // ------------------------------------------------------------------ pilote automatique
    /** [ox], [oy] : coin haut-gauche de la partie VISIBLE dans le viewport ; [w], [h] : sa taille. */
    private fun pilot(i: Int, g: GardenGame, r: GardenRenderer, dt: Float, ox: Float, oy: Float, w: Float, h: Float) {
        // geste en cours : un point par image le long du segment, puis la fin du geste
        if (pT[i] >= 0f) {
            pT[i] += dt
            val k = min(1f, pT[i] / pDur[i])
            push(g, px0[i] + (px1[i] - px0[i]) * k, py0[i] + (py1[i] - py0[i]) * k, true)
            if (k >= 1f) { push(g, 0f, 0f, false); pT[i] = -1f }
            return
        }
        // Topiaire : entre deux plantes, on arrose (la suivante sort toute fleurie)
        if (g.mode == GMode.ZEN) {
            if (g.waterPhase >= 0f) { waterWait[i] += dt; g.holding = waterWait[i] > 0.7f; return }
            waterWait[i] = 0f; g.holding = false
        }
        pCd[i] -= dt
        if (pCd[i] > 0f) return
        when (g.mode) {
            GMode.ZEN -> {
                // une pousse morte au hasard, du côté visible
                val n = g.branches.size
                if (n == 0) { pCd[i] = 0.3f; return }
                var tries = 0
                while (tries++ < 12) {
                    val b = g.branches[Random.nextInt(n)]
                    if (!b.alive || b.structural || !b.outside) continue
                    val t = 0.55f
                    val lx = b.a.x + (b.b.x - b.a.x) * t; val ly = b.a.y + (b.b.y - b.a.y) * t; val lz = b.a.z + (b.b.z - b.a.z) * t
                    val an = Math.toRadians(g.turntable.toDouble()); val ca = cos(an).toFloat(); val sa = sin(an).toFloat()
                    val wx = lx * ca + lz * sa; val wz = -lx * sa + lz * ca
                    if (wz < -0.2f) continue                                     // derrière la plante : pas maintenant
                    if (!r.projectF(wx, ly, wz, pr)) continue
                    if (!inside(pr[0], pr[1], ox, oy, w, h, 0.10f)) continue
                    stroke(i, pr[0], pr[1], r, 0.16f, 0.13f, 0f)
                    pCd[i] = 0.45f + Random.nextFloat() * 0.45f
                    return
                }
                pCd[i] = 0.25f
            }
            GMode.RUSH -> {
                // la pousse la plus avancée (parfois on en laisse filer une : le jardinier panique, c'est vivant)
                var best: Branch? = null; var bestK = -1f
                for (j in 0 until g.branches.size) {
                    val b = g.branches[j]
                    if (!b.alive || b.structural || b.nest || b.tip == null || b.grow < 0.5f) continue
                    val k = b.grow + b.full
                    if (k > bestK) { bestK = k; best = b }
                }
                val b = best ?: run { pCd[i] = 0.15f; return }
                if (Random.nextFloat() < 0.12f && bestK < 1f) { pCd[i] = 0.9f; return }
                if (!r.projectF((b.a.x + b.b.x) * 0.5f, (b.a.y + b.b.y) * 0.5f, (b.a.z + b.b.z) * 0.5f, pr)) { pCd[i] = 0.2f; return }
                if (!r.projectF(b.b.x, b.b.y, b.b.z, pr2)) { pCd[i] = 0.2f; return }
                if (!inside(pr[0], pr[1], ox, oy, w, h, 0.04f)) { pCd[i] = 0.2f; return }
                // geste en travers de la pousse
                val dx = pr2[0] - pr[0]; val dy = pr2[1] - pr[1]; val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                stroke(i, pr[0], pr[1], r, 0.14f, 0.11f, atan2deg(dx / l, dy / l) + 90f)
                pCd[i] = (if (b.big) 0.22f else 0.38f) + Random.nextFloat() * 0.35f
            }
            GMode.SLICE -> {
                // ce qui vole près de son sommet (jamais les abeilles : on apprend à les éviter)
                var f: Flying? = null
                for (j in 0 until g.flying.size) {
                    val o = g.flying[j]
                    if (o.bee || o.nest || o.cuts > 1 || o.vel.y > 2.5f || o.vel.y < -4f) continue
                    if (!r.projectF(o.pos.x, o.pos.y, o.pos.z, pr)) continue
                    if (!inside(pr[0], pr[1], ox, oy, w, h, 0.08f)) continue
                    f = o; break
                }
                if (f == null) { pCd[i] = 0.08f; return }
                r.projectF(f.pos.x, f.pos.y, f.pos.z, pr)
                stroke(i, pr[0], pr[1], r, 0.36f, 0.15f, if (Random.nextBoolean()) 25f + Random.nextFloat() * 30f else 135f + Random.nextFloat() * 30f)
                pCd[i] = 0.35f + Random.nextFloat() * 0.5f
            }
        }
    }

    private fun inside(x: Float, y: Float, ox: Float, oy: Float, w: Float, h: Float, pad: Float): Boolean =
        x > ox + w * pad && x < ox + w * (1f - pad) && y > oy + h * pad && y < oy + h * (1f - pad)

    private fun atan2deg(x: Float, y: Float): Float = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble())).toFloat()

    /** Prépare un geste centré sur (cx, cy), long de [len] × la largeur, en [dur] s, orienté [deg] (0 = aléatoire). */
    private fun stroke(i: Int, cx: Float, cy: Float, r: GardenRenderer, len: Float, dur: Float, deg: Float) {
        val a = Math.toRadians((if (deg == 0f) Random.nextFloat() * 360f else deg + (Random.nextFloat() - 0.5f) * 30f).toDouble())
        val half = len * 0.5f * min(r.viewW.toFloat(), r.viewH * 1.6f)
        val dx = cos(a).toFloat() * half; val dy = sin(a).toFloat() * half
        // toujours de gauche à droite (geste naturel)
        val s = if (dx < 0f) -1f else 1f
        px0[i] = cx - dx * s; py0[i] = cy - dy * s; px1[i] = cx + dx * s; py1[i] = cy + dy * s
        pDur[i] = dur; pT[i] = 0f
        push(gameOf(i), px0[i], py0[i], true)
    }
    private fun gameOf(i: Int) = games[i]

    private fun push(g: GardenGame, x: Float, y: Float, down: Boolean) {
        val p = pool[poolI]; poolI = (poolI + 1) % pool.size
        p[0] = x; p[1] = y; p[2] = if (down) 1f else 0f
        g.swipe.add(p)
    }
}
