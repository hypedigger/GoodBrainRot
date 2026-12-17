package com.goodbrainrot.app.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Vroum Vrouuuuuuum — LE PUBLIC, vivant.
//
//  - au bord de la route : chaque spectateur (hibou, lapin, écureuil) saute avec son élan à lui (tassement à la
//    réception, étirement à l'envol), se balance et agite les bras — cadence, hauteur et phase propres à chacun ;
//  - dans les tribunes de l'arrivée : les 36 spectateurs peints sont détachés de la tribune (atlas vv_fin_crowd,
//    fabriqué par scripts/make_vroum_crowd.py) et se lèvent un par un ; fanions agités, flashs d'appareils photo,
//    et, une fois la ligne franchie, ola sur les tribunes du fond et confettis lancés des gradins.
//
// La ferveur monte à l'approche de la ligne, les tribunes s'embrasent au passage du bolide, tout le monde bondit
// quand il franchit la ligne. Tout est procédural et sans état par spectateur (une graine suffit) : aucune allocation
// par image, les sommets partent directement dans le tampon du renderer.
// ===========================================================================
internal class VroumCrowd(private val gl: VroumRenderer, private val g: VroumGame) {
    private var lastElapsed = -1f
    private var clock = 0f          // horloge des animations : s'emballe un peu une fois la ligne franchie
    private var fever = 0f          // 0..1 : monte à l'approche de la ligne
    private var cel = 0f            // 0..1 : la ligne est franchie, c'est la fête
    private var pulse = 0f          // 0..1 : le bond de tout le public à l'instant où on franchit la ligne

    /** À appeler une fois par image, avant de dessiner. Suit le temps du JEU : en pause, le public se fige avec lui. */
    fun frame() {
        val de = if (lastElapsed < 0f) 0f else (g.elapsed - lastElapsed).coerceIn(0f, 0.1f)
        lastElapsed = g.elapsed
        val crossed = g.finishT >= 0f
        val approach = ((300f - g.finishZ) / 260f).coerceIn(0f, 1f)
        val target = if (g.endless) 0f else if (crossed) 1f else 0.22f + 0.58f * approach
        fever += (target - fever) * min(1f, de * 3f)
        cel += ((if (crossed) 1f else 0f) - cel) * min(1f, de * 4f)
        clock += de * (1f + 0.3f * cel)
        pulse = if (crossed && g.finishT < PULSE_DUR) sin(PI * g.finishT / PULSE_DUR) else 0f
    }

    // ------------------------------------------------------------------ spectateurs du bord de route
    private var pLift = 0f; private var pSy = 1f; private var pLean = 0f; private var pDyL = 0f; private var pDyR = 0f; private var pW = 1.7f; private var pFlip = false

    /** Pose d'un spectateur à cet instant (résultat dans les champs p*). `hype` (0..1, lissé par le jeu) dose tout. */
    private fun pose(d: VDecor) {
        val e = d.hype
        val s1 = d.seed; val s2 = fr(s1 * 7.31f + 0.17f); val s3 = fr(s1 * 13.73f + 0.41f); val s4 = fr(s1 * 29.3f + 0.77f)
        val ph = clock * (1.7f + 1.0f * s2) + s1 * 10f
        val n = floor(ph); val u = ph - n
        // chaque saut a sa hauteur ; le cycle commence à un instant neutre (au sol, ni tassé ni étiré) : pas d'à-coup
        val av = 0.55f + 0.45f * hash01(n.toInt(), (s1 * 65536f).toInt())
        val boost = 1f + 0.35f * cel + 0.3f * pulse
        var lift = 0f; var sy: Float
        if (u < PRE) sy = 1f + 0.09f * e * av * cos(TAU * (0.75f + u / GROUND))                                  // il se ramasse puis se détend
        else if (u < PRE + AIR) { val p = (u - PRE) / AIR; lift = (0.28f + 0.30f * s3) * av * e * boost * 4f * p * (1f - p); sy = 1f + 0.09f * e * av * abs(1f - 2f * p) }
        else sy = 1f + 0.09f * e * av * cos(TAU * (u - PRE - AIR) / GROUND)                                     // réception : il se tasse
        sy += 0.015f * (1f - e) * sin(clock * 2.3f + s1 * TAU)                                                  // au calme : il respire
        pLift = lift; pSy = sy
        pLean = (1.5f * sin(clock * 1.3f + s1 * TAU) + 5f * e * sin(PI * ph + s4 * TAU)) * 0.017453f
        pW = 1.7f + 0.3f * e
        // bras : deux battements par saut ou un seul, ensemble ou en alternance, selon le spectateur
        val a = pW * (0.012f + 0.07f * e)
        val arm = TAU * (ph * (if (s2 > 0.5f) 2f else 1f) + s4)
        pDyL = a * (0.5f * e + sin(arm))
        pDyR = a * (0.5f * e + sin(arm + (if (s3 > 0.5f) PI else 0.6f)))
        pFlip = s4 > 0.5f
    }

    /** Ombre douce au sol, qui rétrécit et pâlit quand il décolle (à dessiner AVANT les sprites, texture disque). */
    fun shadow(d: VDecor, x: Float, gy: Float, z: Float) {
        pose(d)
        val k = min(1f, pLift / 0.6f)
        val hw = pW * (0.46f - 0.14f * k); val hd = hw * 0.42f
        gl.quadFlat(x - hw, x + hw, gy + 0.05f, z - hd, z + hd, 0f, 0f, 0f, 0.30f - 0.13f * k)
    }

    private var qx = 0f; private var qy = 0f; private var qz = 0f; private var qc = 1f; private var qs = 0f; private var qhw = 0f; private var qhh = 0f; private var quMax = 1f; private var qvMax = 1f

    /** Le spectateur lui-même : trois morceaux du sprite (bras gauche, corps, bras droit), penchés autour de ses pieds. */
    fun spectator(d: VDecor, x: Float, gy: Float, z: Float, uMax: Float, vMax: Float, aspect: Float) {
        pose(d)
        qx = x; qy = gy + pLift; qz = z; qc = cos(pLean); qs = sin(pLean)
        qhw = pW * 0.5f / sqrt(pSy); qhh = pW * aspect * pSy; quMax = uMax; qvMax = vMax
        piece(0f, ARM, pDyL, 0f)
        piece(ARM, 1f - ARM, 0f, 0f)
        piece(1f - ARM, 1f, 0f, pDyR)
    }

    /** Tranche verticale [f0, f1] du sprite ; ses bords gauche et droit montent de dl et dr (le bras bat). */
    private fun piece(f0: Float, f1: Float, dl: Float, dr: Float) {
        val lx0 = -qhw + 2f * qhw * f0; val lx1 = -qhw + 2f * qhw * f1
        val u0 = quMax * (if (pFlip) 1f - f0 else f0); val u1 = quMax * (if (pFlip) 1f - f1 else f1)
        gl.quad(qz,
            qx + lx0 * qc - dl * qs, qy + lx0 * qs + dl * qc,
            qx + lx1 * qc - dr * qs, qy + lx1 * qs + dr * qc,
            qx + lx1 * qc - (qhh + dr) * qs, qy + lx1 * qs + (qhh + dr) * qc,
            qx + lx0 * qc - (qhh + dl) * qs, qy + lx0 * qs + (qhh + dl) * qc,
            u0, qvMax, u1, 0f, 1f, 1f, 1f, 1f)
    }

    // ------------------------------------------------------------------ tribunes
    /**
     * Le public d'UNE tribune, par-dessus la tribune vide déjà dessinée (texture : vv_fin_crowd). [mode] 1 = tribune du
     * bord de piste (elle s'embrase quand le bolide passe devant), 2 = tribune du fond (ola une fois la ligne franchie).
     * ([xc], [y]) = bas-centre de la tribune, [w] sa largeur en mètres, [xRoad] le centre de la route à cette distance.
     */
    fun stand(mode: Int, seed: Float, xc: Float, y: Float, z: Float, w: Float, alpha: Float, flip: Boolean, xRoad: Float) {
        if (alpha < 0.02f) return
        // au loin (LOD_FAR) c'est la tribune peinte qui est affichée : en s'approchant, le mouvement naît de zéro
        val amp = smooth((LOD_FAR - z) / 30f)
        val s = w / STAND_W
        val xo = if (flip) xc + w / 2f else xc - w / 2f; val dir = if (flip) -s else s          // texel px -> x = xo + px * dir
        val yTop = y + STAND_H * s                                                              // texel py -> y = yTop - py * s
        val si = (seed * 9973f).toInt()
        var prox = 0f
        if (mode == 1) { val k = (z - (VroumGame.PLAYER_Z + 8f)) / 18f; prox = 1f / (1f + k * k); prox *= prox }
        val heat = max(fever, 0.95f * prox)
        val olaPos = fr(clock * 0.42f) * 1.5f - 0.75f
        for (i in 0 until 36) {
            val o = i * 6
            val row = CELLS[o]; val x0 = CELLS[o + 1]; val y0 = CELLS[o + 2]; val x1 = CELLS[o + 3]; val y1 = CELLS[o + 4]; val ys = CELLS[o + 5]
            val p1 = fr(R1[i] + seed * 7.13f); val p2 = fr(R2[i] + seed * 3.71f); val p3 = fr(R3[i] + seed * 5.37f); val p4 = fr(p1 * 3.7f + p2)
            // chacun entre dans la danse à son heure : les plus timides attendent que la ferveur soit haute
            val gain = smooth((heat - p3 * 0.72f + 0.05f) * 4f)
            val ph = clock * (1.55f + 0.9f * p2) + p1 * 7f
            val n = floor(ph); val u = ph - n
            var lift = 0.3f * (0.5f + 0.5f * sin(clock * 2.1f + p1 * TAU))                      // au calme : il respire
            if (u < AIR) { val p = u / AIR
                lift += (1.8f + 2.4f * p4) * gain * (0.6f + 0.4f * hash01(n.toInt(), si + i * 131)) * (1f + 0.25f * cel + 0.3f * prox) * 4f * p * (1f - p) }
            if (mode == 2 && cel > 0.01f) {
                // ola : une vague traverse les trois tribunes du fond, chaque rangée un rien en retard sur celle de devant
                val k = ((xo + (x0 + x1) * 0.5f * dir - xRoad) / 34f - olaPos + (3 - row) * 0.02f) / 0.17f
                if (k > -1f && k < 1f) { val c = cos(k * PI * 0.5f); lift = max(lift, 5.2f * c * c * cel) }
            }
            lift = amp * min(MAX_LIFT, lift + 4.5f * pulse * (0.65f + 0.35f * p2))
            val lean = amp * (0.35f + 0.9f * gain) * sin(PI * ph + p3 * TAU) * s
            val xa = xo + x0 * dir; val xb = xo + x1 * dir
            val u0 = x0 * TX; val u1 = x1 * TX
            // son corps « sort » de derrière la planche : une ligne de texels étirée du bas de la cellule jusqu'à lui
            val vs = (STRIP_Y + 4 * row + 2) * TX
            gl.quad(z, xa, yTop - y1 * s, xb, yTop - y1 * s, xb, yTop - (ys - lift) * s, xa, yTop - (ys - lift) * s, u0, vs, u1, vs, 1f, 1f, 1f, alpha)
            val yc = if (row == 0) y1 else ys; val yt = if (row == 0) y0 - 1 else y0
            val yBot = yTop - (yc - lift) * s; val yUp = yTop - (yt - lift * 1.07f) * s
            gl.quad(z, xa, yBot, xb, yBot, xb + lean, yUp, xa + lean, yUp, u0, yc * TX, u1, yt * TX, 1f, 1f, 1f, alpha)
            // un sur quatre brandit un fanion, qu'il lève en s'échauffant
            val hp = fr(p1 * 5.3f + p2 * 3.1f)
            if (hp < 0.25f && gain * amp > 0.02f) {
                val side = if (hp < 0.125f) -1f else 1f
                val wave = TAU * (clock * (1.1f + 0.8f * p2)) + p3 * TAU
                pennant(xo, dir, yTop, s, z, (x0 + x1) * 0.5f + side * (x1 - x0) * 0.30f, -(y0 + 5f) + lift, side * 0.25f + 0.5f * sin(wave), side * 0.25f + 0.5f * sin(wave - 0.9f),
                    gain * amp, (hp * 400f).toInt() % 6, 0.8f * sin(clock * 17f + p1 * 40f), alpha)
            }
        }
        // flashs d'appareils photo : de plus en plus nourris ; chaque créneau tire (ou non) sur un spectateur au hasard
        val prob = min(0.95f, 0.08f + 0.25f * fever + 0.45f * cel + 0.45f * prox)
        for (j in 0 until 5) {
            val period = 0.5f + 0.13f * j
            val tt = clock / period + seed * 17f + j * 0.37f
            val n = floor(tt); val ft = (tt - n) * period
            if (ft < FLASH_S && hash01(n.toInt(), si + j * 977) < prob) {
                val env = (1f - ft / FLASH_S) * (1f - ft / FLASH_S)
                val o = (hash01(n.toInt(), si + j * 31 + 5) * 36f).toInt().coerceIn(0, 35) * 6
                val cx = xo + (CELLS[o + 1] + CELLS[o + 3]) * 0.5f * dir; val cy = yTop - (CELLS[o + 2] + 4f) * s
                val h = (6f + 12f * env) * s
                gl.quad(z, cx - h, cy - h, cx + h, cy - h, cx + h, cy + h, cx - h, cy + h, STAR_U0, STAR_V1, STAR_U1, STAR_V0, 1f, 1f, 1f, 0.95f * env * alpha * amp)
            }
        }
        // confettis lancés du haut des gradins une fois la ligne franchie : ils montent, retombent en tournoyant
        if (cel > 0.02f) for (j in 0 until 12) {
            val h1 = hash01(j, si); val h2 = hash01(j, si + 77); val h3 = hash01(j, si + 191)
            val life = 1.7f + 0.9f * h1
            val tt = clock / life + h2
            val n = floor(tt); val age = (tt - n) * life
            val side = if (j % 2 == 0) -1f else 1f
            val cx = xc + side * w * 0.42f - side * (0.8f + 2.6f * hash01(n.toInt(), si + j * 53)) * age + 0.25f * sin(age * 5f + h1 * TAU)
            val cy = yTop - 14f * s + (4.5f + 2.5f * h3) * age - 3.2f * age * age
            val hh = 0.015f + 0.075f * abs(cos(age * 8f + h2 * TAU))
            val c = ((j + n.toInt()) % 6 + 6) % 6 * 3
            val a = cel * alpha * amp * min(1f, age * 10f) * min(1f, (life - age) * 3f)
            gl.quad(z - 0.02f, cx - 0.085f, cy - hh, cx + 0.085f, cy - hh, cx + 0.085f, cy + hh, cx - 0.085f, cy + hh, WHITE_U, WHITE_V, WHITE_U, WHITE_V, PAL[c], PAL[c + 1], PAL[c + 2], a)
        }
    }

    /** Fanion : une hampe qui pivote dans la main (angle [th]) et un triangle de tissu dont la pointe traîne ([th2]). Coordonnées en texels, y vers le haut. */
    private fun pennant(xo: Float, dir: Float, yTop: Float, s: Float, z: Float, ax: Float, ay: Float, th: Float, th2: Float, grow: Float, color: Int, ripple: Float, alpha: Float) {
        val dx = sin(th); val dy = cos(th)
        val len = 12f * grow
        val bx = ax + dx * len; val by = ay + dy * len                      // sommet de la hampe
        val px = dy * 0.45f; val py = -dx * 0.45f
        gl.quad(z, xo + (ax - px) * dir, yTop + (ay - py) * s, xo + (ax + px) * dir, yTop + (ay + py) * s, xo + (bx + px) * dir, yTop + (by + py) * s, xo + (bx - px) * dir, yTop + (by - py) * s,
            WHITE_U, WHITE_V, WHITE_U, WHITE_V, 0.30f, 0.17f, 0.10f, alpha)
        val cx = ax + dx * len * 0.5f; val cy = ay + dy * len * 0.5f      // bas du tissu sur la hampe
        val mx = (bx + cx) * 0.5f; val my = (by + cy) * 0.5f
        val tx = mx + (cos(th2) * 8f - sin(th2) * ripple) * grow; val ty = my + (-sin(th2) * 8f - cos(th2) * ripple) * grow
        val c = color * 3
        gl.quad(z, xo + cx * dir, yTop + cy * s, xo + bx * dir, yTop + by * s, xo + tx * dir, yTop + ty * s, xo + tx * dir, yTop + ty * s,
            WHITE_U, WHITE_V, WHITE_U, WHITE_V, PAL[c], PAL[c + 1], PAL[c + 2], alpha)
    }

    private fun fr(x: Float) = x - floor(x)
    private fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun hash01(a: Int, b: Int): Float {
        var h = a * 374761393 + b * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777216f
    }

    companion object {
        private const val PI = 3.1415927f
        private const val TAU = 6.2831855f
        private const val PRE = 0.1f            // fractions du cycle d'un saut : élan, vol, réception
        private const val AIR = 0.6f
        private const val GROUND = 0.4f
        private const val ARM = 0.30f           // part du sprite (de chaque côté) qui bat comme un bras
        private const val PULSE_DUR = 1.1f      // durée du bond général quand la ligne est franchie (s)
        private const val FLASH_S = 0.16f       // durée d'un flash (s)
        private const val MAX_LIFT = 8f         // texels : au-delà, l'ombre du gradin dépasserait de la planche
        const val LOD_FAR = 115f                // au-delà (m), la tribune peinte suffit : ses spectateurs font quelques pixels
        const val STAND_W = 255f                // taille du sprite de tribune, en texels
        const val STAND_H = 159f
        private const val TX = 1f / 256f        // un texel de l'atlas vv_fin_crowd
        private const val STRIP_Y = 164         // première ligne des bandes « corps étiré » de l'atlas (4 lignes par rangée)
        private const val WHITE_U = 24f / 256f; private const val WHITE_V = 208f / 256f
        private const val STAR_U0 = 66f / 256f; private const val STAR_U1 = 126f / 256f; private const val STAR_V0 = 178f / 256f; private const val STAR_V1 = 238f / 256f
        private val PAL = floatArrayOf(1f, 0.27f, 0.27f, 1f, 0.85f, 0.2f, 0.3f, 0.85f, 0.42f, 0.25f, 0.8f, 1f, 1f, 0.42f, 0.75f, 1f, 1f, 1f)
        // rangée, x0, y0, x1, y1, ligne étirée (texels de vv_fin_crowd) — généré par scripts/make_vroum_crowd.py
        private val CELLS = intArrayOf(
            0, 20, 20, 44, 37, 35,  0, 45, 21, 68, 47, 37,  0, 68, 19, 92, 47, 35,  0, 92, 23, 116, 39, 35,  0, 116, 19, 139, 40, 37,  0, 142, 19, 163, 41, 35,  0, 163, 21, 187, 47, 37,  0, 187, 20, 211, 47, 35,  0, 211, 20, 235, 43, 35,
            1, 18, 36, 42, 60, 59,  1, 42, 37, 67, 60, 59,  1, 67, 36, 92, 60, 59,  1, 92, 36, 116, 60, 59,  1, 116, 37, 140, 60, 59,  1, 140, 36, 165, 60, 59,  1, 165, 38, 189, 60, 59,  1, 189, 36, 213, 60, 59,  1, 213, 36, 238, 60, 59,
            2, 14, 68, 39, 93, 92,  2, 39, 68, 64, 93, 92,  2, 64, 68, 90, 93, 92,  2, 90, 67, 115, 93, 92,  2, 115, 68, 140, 93, 92,  2, 140, 68, 166, 93, 92,  2, 166, 65, 192, 93, 92,  2, 192, 71, 217, 93, 92,  2, 217, 71, 242, 93, 92,
            3, 12, 101, 37, 130, 129,  3, 37, 106, 62, 130, 129,  3, 62, 105, 89, 130, 129,  3, 89, 101, 114, 130, 129,  3, 114, 106, 140, 130, 129,  3, 140, 106, 167, 130, 129,  3, 167, 106, 194, 130, 129,  3, 194, 106, 220, 130, 129,  3, 220, 106, 244, 130, 129,
        )
        // trois tirages fixes par spectateur (phase, cadence, tempérament) ; la graine de la tribune les décale
        private val R1 = FloatArray(36); private val R2 = FloatArray(36); private val R3 = FloatArray(36)
        init { val r = java.util.Random(20260417L); for (i in 0 until 36) { R1[i] = r.nextFloat(); R2[i] = r.nextFloat(); R3[i] = r.nextFloat() } }
    }
}
