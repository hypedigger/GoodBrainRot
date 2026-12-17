package com.goodbrainrot.app.ui.bubbles

import java.util.Random
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Les bulles » — simulation (aucun appel OpenGL ici).
//
// Le monde est en pixels, origine en haut à gauche, y vers le bas : le même repère que les
// touchers Compose. Il est lu et avancé par le thread GL (BubblesRenderer) et touché par le thread
// principal (tap, changement de phase) : tout accès passe par `synchronized(world)`.
//
// Règles de jeu reprises telles quelles de l'ancienne version Compose : 7 bulles à la fois,
// 14 % de grosses bulles (5 points), diamètre 64-116 dp (150-200 dp pour les grosses), montée en
// 4,2-7,8 s divisée par la vitesse du niveau, réapparition immédiate après un éclatement.
// Rien n'est alloué pendant une partie : bulles, éclats et particules vivent dans des tableaux fixes.
// ===========================================================================

internal class Bubble {
    var active = false
    var kind = KIND_GAME
    var x = 0f; var y = 0f; var r = 0f
    var baseX = 0f
    var progress = 0f; var durMs = 5000f; var delayMs = 0f
    var swayAmp = 0f; var swayFreq = 0f; var swayPhase = 0f
    var seed = 0f; var hue = 0f; var giant = false
    var wob = 0f; var age = 0f
    var kx = 0f; var ky = 0f; var kvx = 0f; var kvy = 0f   // petit décalage élastique quand une voisine éclate
    var blur = 0f; var alpha = 1f; var fade = 1f
    // grosse bulle : touchers déjà encaissés, écrasement élastique (ressort) et éclair du film à chaque toucher
    var hits = 0
    var sq = 0f; var sqv = 0f
    var glint = 0f

    /** Rayon affiché : la grosse bulle rapetisse un peu à chaque toucher et se déforme comme de la gelée. */
    fun drawR(): Float = r * (1f - 0.07f * hits) * (1f + 0.24f * sq)

    companion object { const val KIND_GAME = 0; const val KIND_FAR = 1; const val KIND_SHOW = 2 }
}

/** Film d'une bulle qui se déchire (quelques dixièmes de seconde après le toucher). */
internal class PopFx {
    var active = false
    var x = 0f; var y = 0f; var r = 0f
    var seed = 0f; var hue = 0f; var giant = false; var wob = 0f
    var t = 0f; var dur = 0.16f
    var tapX = 0f; var tapY = 0f   // point touché, en unités de rayon (y vers le haut)
}

internal class BubblesWorld(val dp: Float) {
    companion object {
        const val SLOTS = 7
        const val FAR = 14
        const val SHOW = 5
        const val MAX_BUBBLES = SLOTS + FAR + SHOW
        const val MAX_POPS = 24
        const val MAX_PARTS = 640
        const val MAX_AMB = 44

        const val MODE_MENU = 0; const val MODE_PLAY = 1; const val MODE_OVER = 2
        const val K_GLOW = 0f; const val K_DROP = 1f; const val K_RING = 2f; const val K_STAR = 3f

        const val HIT_MISS = 0; const val HIT_NORMAL = 1; const val HIT_GIANT = 2
        /** Toucher encaissé par une grosse bulle qui n'éclate pas encore. */
        const val HIT_GIANT_TAP = 3
        /** Touchers nécessaires pour faire éclater une grosse bulle. */
        const val GIANT_HITS = 5
        private const val GIANT_CHANCE = 0.14f
    }

    private val rnd = Random()

    var w = 0f; private set
    var h = 0f; private set
    var mode = MODE_MENU; private set
    /** Décor affiché en jeu : 0 lagon (Bébé), 1 ciel du soir (Enfant), 2 nuit polaire (Expert). */
    var scene = 0; private set
    @Volatile var paused = false
    /** Dernières secondes de la partie : le décor rosit en rythme (remplace l'ancien voile clignotant). */
    @Volatile var urgent = false
    var speed = 1f; private set
    var time = 0f; private set

    var flash = 0f; private set          // éclair bref quand une grosse bulle éclate
    var urgentAmt = 0f; private set
    var dim = 0f; private set            // décor assombri derrière l'écran de fin
    var trans = 1f; private set          // 0 → 1 : la carte du niveau choisi s'ouvre en plein écran
    var transCard = -1; private set
    var menuFade = 0f; private set       // apparition des cartes du menu
    /** Cartes du menu (gauche, haut, droite, bas en px) × 3 ; largeur nulle = inconnue. */
    val cards = FloatArray(12)

    val bubbles = Array(MAX_BUBBLES) { Bubble() }
    val pops = Array(MAX_POPS) { PopFx() }

    // particules (structure de tableaux, retrait par échange avec la dernière)
    var pN = 0; private set
    val px = FloatArray(MAX_PARTS); val py = FloatArray(MAX_PARTS)
    val pvx = FloatArray(MAX_PARTS); val pvy = FloatArray(MAX_PARTS)
    val pSize = FloatArray(MAX_PARTS); val pGrow = FloatArray(MAX_PARTS)
    val pLife = FloatArray(MAX_PARTS); val pMax = FloatArray(MAX_PARTS)
    val pR = FloatArray(MAX_PARTS); val pG = FloatArray(MAX_PARTS); val pB = FloatArray(MAX_PARTS); val pA = FloatArray(MAX_PARTS)
    val pKind = FloatArray(MAX_PARTS); val pParam = FloatArray(MAX_PARTS)
    private val pGrav = FloatArray(MAX_PARTS); private val pDrag = FloatArray(MAX_PARTS)

    // poussières d'ambiance (plancton, pollen doré, poudre d'étoiles) : elles ne meurent pas, elles bouclent
    var aN = 0; private set
    val ax = FloatArray(MAX_AMB); val ay = FloatArray(MAX_AMB)
    private val avx = FloatArray(MAX_AMB); private val avy = FloatArray(MAX_AMB)
    val aSize = FloatArray(MAX_AMB); val aPhase = FloatArray(MAX_AMB); val aAlpha = FloatArray(MAX_AMB)
    var ambR = 1f; private set
    var ambG = 1f; private set
    var ambB = 1f; private set
    private var ambScene = -1

    /** Touchers encaissés par la dernière grosse bulle touchée (1 à GIANT_HITS - 1), pour le son. */
    var lastHits = 0; private set

    private var celebrateLeft = 0
    private var celebrateT = 0f
    private var hr = 0f; private var hg = 0f; private var hb = 0f   // sortie de hsv()

    init {
        for (i in 0 until SLOTS) bubbles[i].kind = Bubble.KIND_GAME
        for (i in SLOTS until SLOTS + FAR) bubbles[i].kind = Bubble.KIND_FAR
        for (i in SLOTS + FAR until MAX_BUBBLES) bubbles[i].kind = Bubble.KIND_SHOW
    }

    // ------------------------------------------------------------------ phases

    fun resize(nw: Float, nh: Float) {
        if (nw == w && nh == h) return
        val first = w == 0f
        w = nw; h = nh
        for (i in SLOTS until SLOTS + FAR) spawnFar(bubbles[i], scatter = true)
        if (first || mode != MODE_PLAY) for (i in SLOTS + FAR until MAX_BUBBLES) spawnShow(bubbles[i], scatter = true)
        // (bulles de jeu : gardées, simplement ramenées dans la nouvelle largeur)
        for (i in 0 until SLOTS) { val b = bubbles[i]; if (b.active) b.baseX = b.baseX.coerceIn(b.r, max(b.r, w - b.r)) }
        initAmbient()
    }

    fun toMenu() {
        mode = MODE_MENU
        urgent = false
        trans = 1f; transCard = -1
        for (i in 0 until SLOTS) bubbles[i].active = false
        for (i in SLOTS + FAR until MAX_BUBBLES) { val b = bubbles[i]; if (!b.active || b.fade < 1f) spawnShow(b, scatter = true) }
        initAmbient()
    }

    /** Lance une partie : [level] 0-2 choisit le décor, [speedFactor] est la vitesse du niveau (inchangée). */
    fun startGame(level: Int, speedFactor: Float) {
        scene = level.coerceIn(0, 2)
        speed = speedFactor
        transCard = if (mode == MODE_MENU && cardKnown(scene)) scene else -1
        trans = if (transCard >= 0) 0f else 1f
        mode = MODE_PLAY
        urgent = false; celebrateLeft = 0
        for (i in 0 until SLOTS) {
            val b = bubbles[i]
            b.active = true; b.delayMs = i * 350f; b.progress = 0f; b.r = 0f; b.fade = 1f
            if (b.delayMs <= 0f) spawnGame(b)
        }
        initAmbient()
    }

    /** Fin de partie : les bulles encore à l'écran éclatent toutes seules (ni son ni points). */
    fun finish() {
        if (mode != MODE_PLAY) return
        mode = MODE_OVER
        urgent = false
        for (i in 0 until SLOTS) {
            val b = bubbles[i]
            if (b.active && b.r > 0f && b.y > -b.r && b.y < h + b.r) burst(b, b.x, b.y - b.r * 0.4f, light = true)
            b.active = false
        }
        for (i in SLOTS + FAR until MAX_BUBBLES) spawnShow(bubbles[i], scatter = false)
    }

    /** Nouveau record : quelques gerbes d'étoiles réparties sur l'écran. */
    fun celebrate() { celebrateLeft = 6; celebrateT = 0f }

    fun setCard(i: Int, l: Float, t: Float, r: Float, b: Float) {
        cards[i * 4] = l; cards[i * 4 + 1] = t; cards[i * 4 + 2] = r; cards[i * 4 + 3] = b
    }
    fun cardKnown(i: Int) = cards[i * 4 + 2] - cards[i * 4] > 1f

    // ------------------------------------------------------------------ toucher

    /**
     * Toucher en (tx, ty). Tolérant : la zone sensible dépasse un peu la bulle (comme l'ancien carré
     * englobant) et, si deux bulles se chevauchent, c'est la plus proche du doigt qui éclate.
     */
    fun tap(tx: Float, ty: Float): Int {
        if (mode != MODE_PLAY || paused || w == 0f) return HIT_MISS
        var best: Bubble? = null
        var bestD = Float.MAX_VALUE
        for (i in 0 until SLOTS) {
            val b = bubbles[i]
            if (!b.active || b.r <= 0f || b.delayMs > 0f) continue
            val dx = tx - b.x; val dy = ty - b.y
            val d = sqrt(dx * dx + dy * dy)
            val br = b.drawR()
            if (d <= br * 1.15f + 8f * dp) {
                val nd = d / br
                if (nd < bestD) { bestD = nd; best = b }
            }
        }
        val b = best
        if (b == null) {
            // toucher dans le vide : un petit rond de lumière, pour que le geste « fasse » quelque chose
            emit(K_RING, tx, ty, 0f, 0f, 9f * dp, 0.26f, 1f, 1f, 1f, 0.24f, 0f, 0f, 95f * dp, 0.12f)
            return HIT_MISS
        }
        val giant = b.giant
        if (giant && b.hits < GIANT_HITS - 1) {
            hitGiant(b, tx, ty)
            lastHits = b.hits
            return HIT_GIANT_TAP
        }
        burst(b, tx, ty, light = false)
        spawnGame(b)   // la bulle suivante repart aussitôt du bas, comme avant
        return if (giant) HIT_GIANT else HIT_NORMAL
    }

    // ------------------------------------------------------------------ avance

    fun update(dtRaw: Float) {
        if (w == 0f) return
        val dt = if (paused) 0f else dtRaw
        time += dt
        if (time > 7200f) time -= 7200f
        flash = max(0f, flash - dt * 3.2f)
        urgentAmt += ((if (urgent && mode == MODE_PLAY) 1f else 0f) - urgentAmt) * min(1f, dt * 8f)
        dim += ((if (mode == MODE_OVER) 1f else 0f) - dim) * min(1f, dt * 4f)
        if (trans < 1f) trans = min(1f, trans + dt / 0.5f)
        val wantMenu = mode == MODE_MENU && cardKnown(0)
        menuFade = if (wantMenu) min(1f, menuFade + dt / 0.35f) else if (mode == MODE_MENU) 0f else menuFade

        val dtMs = dt * 1000f
        for (i in 0 until MAX_BUBBLES) {
            val b = bubbles[i]
            if (!b.active) continue
            if (b.delayMs > 0f) {
                b.delayMs -= dtMs
                if (b.delayMs <= 0f) { b.delayMs = 0f; spawnGame(b) }
                continue
            }
            b.age += dt
            b.progress += dtMs / b.durMs
            if (b.progress >= 1f) {
                when (b.kind) {
                    Bubble.KIND_GAME -> spawnGame(b)
                    Bubble.KIND_FAR -> spawnFar(b, scatter = false)
                    else -> if (mode == MODE_PLAY) { b.active = false; continue } else spawnShow(b, scatter = false)
                }
            }
            // les bulles « vitrine » du menu s'effacent quand la partie commence
            if (b.kind == Bubble.KIND_SHOW) {
                b.fade = if (mode == MODE_PLAY) max(0f, b.fade - dt * 2.5f) else min(1f, b.fade + dt * 2f)
                if (b.fade <= 0f) { b.active = false; continue }
            }
            // ressort amorti : la bulle bousculée revient à sa place
            b.kvx += (-70f * b.kx - 9f * b.kvx) * dt
            b.kvy += (-70f * b.ky - 9f * b.kvy) * dt
            b.kx += b.kvx * dt; b.ky += b.kvy * dt
            b.wob += (0f - b.wob) * min(1f, dt * 2.6f)
            if (b.giant) {
                b.sqv += (-260f * b.sq - 9f * b.sqv) * dt
                b.sq = (b.sq + b.sqv * dt).coerceIn(-1f, 1f)
                b.glint = max(0f, b.glint - dt * 3.4f)
            }
            val travel = h + b.r * 4f
            val sway = sin(b.age * b.swayFreq + b.swayPhase) * b.swayAmp
            b.x = (b.baseX + sway).coerceIn(min(b.r, w * 0.5f), max(w - b.r, w * 0.5f)) + b.kx
            b.y = h - travel * b.progress + b.r + b.ky
        }

        for (i in 0 until MAX_POPS) {
            val p = pops[i]
            if (!p.active) continue
            p.t += dt / p.dur
            if (p.t >= 1f) p.active = false
        }

        var i = 0
        while (i < pN) {
            pLife[i] -= dt
            if (pLife[i] <= 0f) { removePart(i); continue }
            val drag = max(0f, 1f - pDrag[i] * dt)
            pvx[i] *= drag; pvy[i] = pvy[i] * drag + pGrav[i] * dt
            px[i] += pvx[i] * dt; py[i] += pvy[i] * dt
            pSize[i] += pGrow[i] * dt
            i++
        }

        for (k in 0 until aN) {
            ax[k] += (avx[k] + sin(time * 0.6f + aPhase[k] * 6.28f) * 5f * dp) * dt
            ay[k] += avy[k] * dt
            val m = 12f * dp
            if (ax[k] < -m) ax[k] += w + 2 * m else if (ax[k] > w + m) ax[k] -= w + 2 * m
            if (ay[k] < -m) ay[k] += h + 2 * m else if (ay[k] > h + m) ay[k] -= h + 2 * m
        }

        if (celebrateLeft > 0) {
            celebrateT -= dt
            if (celebrateT <= 0f) {
                celebrateT = 0.42f; celebrateLeft--
                starBurst(w * (0.15f + 0.7f * rnd.nextFloat()), h * (0.12f + 0.5f * rnd.nextFloat()), 50f * dp, 16)
            }
        }
    }

    // ------------------------------------------------------------------ naissance des bulles

    private fun spawnGame(b: Bubble) {
        b.kind = Bubble.KIND_GAME
        b.giant = rnd.nextFloat() < GIANT_CHANCE
        val sizeDp = if (b.giant) 150 + rnd.nextInt(50) else 64 + rnd.nextInt(52)
        b.r = sizeDp * dp * 0.5f
        b.baseX = b.r + max(0f, w - 2f * b.r) * rnd.nextFloat()
        b.hue = rnd.nextInt(6) / 6f
        b.seed = rnd.nextFloat()
        val base = 4200 + rnd.nextInt(3600)
        b.durMs = max(700f, base / speed)
        b.progress = 0f; b.age = 0f
        b.swayAmp = (5f + 6f * rnd.nextFloat()) * dp
        b.swayFreq = 0.6f + 0.7f * rnd.nextFloat()
        b.swayPhase = rnd.nextFloat() * 6.28f
        b.wob = 0.035f
        b.kx = 0f; b.ky = 0f; b.kvx = 0f; b.kvy = 0f
        b.blur = 0f; b.alpha = 1f; b.fade = 1f
        b.hits = 0; b.sq = 0f; b.sqv = 0f; b.glint = 0f
        b.x = b.baseX; b.y = h + b.r
    }

    /**
     * Toucher sur une grosse bulle qui tient encore : elle s'écrase sous le doigt puis rebondit comme de la
     * gelée, recule un peu, rapetisse d'un cran, son film s'illumine, et une petite gerbe de gouttes part
     * du point touché. Plus elle a encaissé de touchers, plus la réaction est vive.
     */
    private fun hitGiant(b: Bubble, tx: Float, ty: Float) {
        b.hits++
        val k = b.hits / (GIANT_HITS - 1f)
        b.sqv -= 7.5f + 3f * k
        b.wob = min(0.13f, b.wob + 0.06f + 0.03f * k)
        b.glint = 1f
        val r = b.drawR()
        var dx = b.x - tx; var dy = b.y - ty
        val dl = sqrt(dx * dx + dy * dy)
        if (dl > 1f) { dx /= dl; dy /= dl } else { dx = 0f; dy = -1f }
        b.kvx += dx * 210f * dp; b.kvy += dy * 210f * dp
        // onde qui part du doigt + éclat bref
        emit(K_RING, tx, ty, 0f, 0f, r * 0.18f, 0.32f, 1f, 1f, 1f, 0.55f, 0f, 0f, r * 1.25f, 0.07f)
        emit(K_GLOW, tx, ty, 0f, 0f, r * 0.45f, 0.14f, 1f, 0.95f, 0.85f, 0.30f, 0f, 0f, r * 0.5f, 0f)
        // gouttelettes arc-en-ciel, projetées vers le doigt (le film « crache » un peu)
        val n = 7 + b.hits * 2
        for (j in 0 until n) {
            val a = (j + rnd.nextFloat() * 0.7f) / n * 6.2832f
            val ox = cos(a); val oy = sin(a)
            var vx = ox - dx * 0.9f; var vy = oy - dy * 0.9f
            val vl = max(0.2f, sqrt(vx * vx + vy * vy)); vx /= vl; vy /= vl
            val sp = r * (0.9f + 1.3f * rnd.nextFloat())
            hsv(j.toFloat() / n + b.hue, 0.5f, 1f)
            emit(K_DROP, tx + ox * r * 0.10f, ty + oy * r * 0.10f, vx * sp, vy * sp - 40f * dp,
                (1.5f + 1.6f * rnd.nextFloat()) * dp, 0.32f + 0.22f * rnd.nextFloat(), hr, hg, hb, 0.9f, 620f * dp, 2.6f, 0f, 0f)
        }
        // les voisines sentent le choc, en plus doux qu'un éclatement
        val reach = r * 2.2f
        for (i in 0 until MAX_BUBBLES) {
            val o = bubbles[i]
            if (o === b || !o.active || o.kind == Bubble.KIND_FAR || o.r <= 0f) continue
            val ex = o.x - b.x; val ey = o.y - b.y
            val d = sqrt(ex * ex + ey * ey)
            if (d > reach + o.r || d < 1f) continue
            val s = 1f - d / (reach + o.r)
            o.wob = min(0.11f, o.wob + 0.04f * s)
            o.kvx += ex / d * s * 120f * dp; o.kvy += ey / d * s * 120f * dp
        }
    }

    private fun spawnFar(b: Bubble, scatter: Boolean) {
        b.active = true; b.giant = false
        val depth = rnd.nextFloat()                    // 0 = assez proche, 1 = tout au fond
        b.r = (13f - 8.5f * depth) * dp
        b.baseX = w * rnd.nextFloat()
        b.hue = rnd.nextInt(6) / 6f; b.seed = rnd.nextFloat()
        b.durMs = (13000f + 16000f * depth) * (0.85f + 0.3f * rnd.nextFloat())
        b.progress = if (scatter) rnd.nextFloat() else 0f
        b.age = rnd.nextFloat() * 10f
        b.swayAmp = (4f + 8f * rnd.nextFloat()) * dp
        b.swayFreq = 0.3f + 0.5f * rnd.nextFloat(); b.swayPhase = rnd.nextFloat() * 6.28f
        b.wob = 0f; b.kx = 0f; b.ky = 0f; b.kvx = 0f; b.kvy = 0f
        b.blur = 0.30f + 0.70f * depth
        b.alpha = 0.80f - 0.40f * depth; b.fade = 1f
        b.x = b.baseX; b.y = h - (h + b.r * 4f) * b.progress + b.r
    }

    private fun spawnShow(b: Bubble, scatter: Boolean) {
        b.active = true; b.giant = false
        b.r = (20f + 26f * rnd.nextFloat()) * dp
        b.baseX = b.r + max(0f, w - 2f * b.r) * rnd.nextFloat()
        b.hue = rnd.nextInt(6) / 6f; b.seed = rnd.nextFloat()
        b.durMs = 9000f + 8000f * rnd.nextFloat()
        b.progress = if (scatter) rnd.nextFloat() * 0.9f else -0.25f * rnd.nextFloat()
        b.age = 0f
        b.swayAmp = (8f + 10f * rnd.nextFloat()) * dp
        b.swayFreq = 0.4f + 0.5f * rnd.nextFloat(); b.swayPhase = rnd.nextFloat() * 6.28f
        b.wob = 0.02f; b.kx = 0f; b.ky = 0f; b.kvx = 0f; b.kvy = 0f
        b.blur = 0f; b.alpha = 1f; b.fade = if (scatter) 1f else 0f
        b.x = b.baseX; b.y = h - (h + b.r * 4f) * b.progress + b.r
    }

    // ------------------------------------------------------------------ éclatement

    private fun burst(b: Bubble, tx: Float, ty: Float, light: Boolean) {
        val cx = b.x; val cy = b.y; val r = b.drawR()
        // 1) le film qui se déchire à partir du doigt
        for (i in 0 until MAX_POPS) {
            val p = pops[i]
            if (p.active) continue
            p.active = true
            p.x = cx; p.y = cy; p.r = r; p.seed = b.seed; p.hue = b.hue; p.giant = b.giant; p.wob = b.wob
            p.t = 0f; p.dur = if (b.giant) 0.24f else 0.17f
            var ux = (tx - cx) / r; var uy = -(ty - cy) / r
            val ul = sqrt(ux * ux + uy * uy)
            if (ul > 0.92f) { ux *= 0.92f / ul; uy *= 0.92f / ul }
            p.tapX = ux; p.tapY = uy
            break
        }
        // direction « à l'opposé du doigt » : le film se rétracte de ce côté, les gouttes partent surtout par là
        var awx = cx - tx; var awy = cy - ty
        val awl = sqrt(awx * awx + awy * awy)
        if (awl > r * 0.08f) { awx /= awl; awy /= awl } else { awx = 0f; awy = -1f }

        tint(b.hue)
        val tr = hr; val tg = hg; val tb = hb
        // 2) onde + éclair
        emit(K_RING, cx, cy, 0f, 0f, r * 1.0f, 0.30f, 1f, 1f, 1f, if (light) 0.35f else 0.60f, 0f, 0f, r * 1.9f, 0.085f)
        emit(K_GLOW, cx, cy, 0f, 0f, r * 1.25f, 0.16f, 1f, 1f, 1f, if (light) 0.18f else 0.34f, 0f, 0f, r * 1.5f, 0f)
        // 3) couronne de gouttelettes, avec un peu de pesanteur
        val n = if (light) 9 else if (b.giant) 34 else min(24, 12 + (r / dp / 7f).toInt())
        val g = 780f * dp
        for (k in 0 until n) {
            val a = (k + rnd.nextFloat() * 0.8f) / n * 6.2832f
            val ox = cos(a); val oy = sin(a)
            var dx = ox + awx * 0.55f; var dy = oy + awy * 0.55f
            val dl = max(0.2f, sqrt(dx * dx + dy * dy)); dx /= dl; dy /= dl
            val sp = max(150f * dp, r * (1.7f + 2.6f * rnd.nextFloat()))
            val size = (1.7f + 2.3f * rnd.nextFloat()) * dp * (if (b.giant) 1.3f else 1f)
            if (b.giant) hsv(k.toFloat() / n, 0.55f, 1f) else { hr = 0.72f + 0.28f * tr; hg = 0.72f + 0.28f * tg; hb = 0.72f + 0.28f * tb }
            emit(K_DROP, cx + ox * r * 0.92f, cy + oy * r * 0.92f, dx * sp, dy * sp - 60f * dp, size,
                0.42f + 0.36f * rnd.nextFloat(), hr, hg, hb, 0.95f, g, 2.4f, 0f, 0f)
        }
        // 4) brume fine, très brève
        if (!light) for (k in 0 until 8) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = r * (2.5f + 3f * rnd.nextFloat())
            emit(K_GLOW, cx + cos(a) * r * 0.8f, cy + sin(a) * r * 0.8f, cos(a) * sp, sin(a) * sp, (1.2f + rnd.nextFloat()) * dp,
                0.22f + 0.12f * rnd.nextFloat(), 1f, 1f, 1f, 0.8f, 0f, 5f, 0f, 0f)
        }
        // 5) grosse bulle : seconde onde colorée, pluie d'étoiles arc-en-ciel, éclair sur tout le décor
        if (b.giant && !light) {
            emit(K_RING, cx, cy, 0f, 0f, r * 0.7f, 0.55f, 1f, 0.80f, 0.95f, 0.55f, 0f, 0f, r * 2.6f, 0.06f)
            emit(K_RING, cx, cy, 0f, 0f, r * 0.4f, 0.75f, 0.70f, 0.95f, 1f, 0.40f, 0f, 0f, r * 2.4f, 0.045f)
            starBurst(cx, cy, r, 18)
            flash = 1f
        }
        // 6) les voisines sont bousculées et se mettent à trembloter
        val reach = r * (if (b.giant) 4.5f else 3.2f)
        for (i in 0 until MAX_BUBBLES) {
            val o = bubbles[i]
            if (o === b || !o.active || o.kind == Bubble.KIND_FAR || o.r <= 0f) continue
            val dx = o.x - cx; val dy = o.y - cy
            val d = sqrt(dx * dx + dy * dy)
            if (d > reach + o.r || d < 1f) continue
            val s = 1f - d / (reach + o.r)
            val k = s * s * (if (b.giant) 1.8f else 1f)
            o.wob = min(0.11f, o.wob + 0.075f * k)
            o.kvx += dx / d * k * 260f * dp; o.kvy += dy / d * k * 260f * dp
        }
    }

    private fun starBurst(cx: Float, cy: Float, r: Float, n: Int) {
        for (k in 0 until n) {
            val a = (k + rnd.nextFloat()) / n * 6.2832f
            val sp = max(120f * dp, r * (1.2f + 2.2f * rnd.nextFloat()))
            hsv(rnd.nextFloat(), 0.45f, 1f)
            emit(K_STAR, cx + cos(a) * r * 0.5f, cy + sin(a) * r * 0.5f, cos(a) * sp, sin(a) * sp - 90f * dp,
                (7f + 8f * rnd.nextFloat()) * dp, 0.75f + 0.55f * rnd.nextFloat(), hr, hg, hb, 1f, 330f * dp, 1.9f, 0f, rnd.nextFloat())
        }
    }

    // ------------------------------------------------------------------ particules

    private fun emit(kind: Float, x: Float, y: Float, vx: Float, vy: Float, size: Float, life: Float,
                     r: Float, g: Float, b: Float, a: Float, grav: Float, drag: Float, grow: Float, param: Float) {
        if (pN >= MAX_PARTS) return
        val i = pN++
        pKind[i] = kind; px[i] = x; py[i] = y; pvx[i] = vx; pvy[i] = vy
        pSize[i] = size; pGrow[i] = grow; pLife[i] = life; pMax[i] = life
        pR[i] = r; pG[i] = g; pB[i] = b; pA[i] = a
        pGrav[i] = grav; pDrag[i] = drag; pParam[i] = param
    }

    private fun removePart(i: Int) {
        val l = --pN
        if (i == l) return
        pKind[i] = pKind[l]; px[i] = px[l]; py[i] = py[l]; pvx[i] = pvx[l]; pvy[i] = pvy[l]
        pSize[i] = pSize[l]; pGrow[i] = pGrow[l]; pLife[i] = pLife[l]; pMax[i] = pMax[l]
        pR[i] = pR[l]; pG[i] = pG[l]; pB[i] = pB[l]; pA[i] = pA[l]
        pGrav[i] = pGrav[l]; pDrag[i] = pDrag[l]; pParam[i] = pParam[l]
    }

    /** Vitesse courante d'une particule (px/s), pour étirer les gouttes dans le sens du mouvement. */
    fun partSpeed(i: Int): Float = sqrt(pvx[i] * pvx[i] + pvy[i] * pvy[i])

    private fun initAmbient() {
        if (w == 0f) return
        val s = if (mode == MODE_MENU) 3 else scene
        if (s == ambScene && aN > 0) return
        ambScene = s
        aN = when (s) { 0 -> 40; 1 -> 30; 2 -> 22; else -> 26 }
        when (s) {
            0 -> { ambR = 0.80f; ambG = 1.00f; ambB = 0.95f }     // plancton
            1 -> { ambR = 1.00f; ambG = 0.86f; ambB = 0.60f }     // pollen doré
            2 -> { ambR = 0.75f; ambG = 0.95f; ambB = 1.00f }     // poudre d'étoiles
            else -> { ambR = 0.85f; ambG = 0.90f; ambB = 1.00f }
        }
        for (k in 0 until aN) {
            ax[k] = w * rnd.nextFloat(); ay[k] = h * rnd.nextFloat()
            val depth = rnd.nextFloat()
            aSize[k] = (if (depth > 0.86f) 7f + 7f * rnd.nextFloat() else 1.3f + 1.9f * rnd.nextFloat()) * dp
            aAlpha[k] = if (depth > 0.86f) 0.10f else 0.30f + 0.45f * rnd.nextFloat()
            aPhase[k] = rnd.nextFloat()
            when (s) {
                0 -> { avx[k] = (-4f + 8f * rnd.nextFloat()) * dp; avy[k] = (-9f + 5f * rnd.nextFloat()) * dp }
                1 -> { avx[k] = (5f + 9f * rnd.nextFloat()) * dp; avy[k] = (-5f + 6f * rnd.nextFloat()) * dp }
                2 -> { avx[k] = (-2f + 4f * rnd.nextFloat()) * dp; avy[k] = (2f + 5f * rnd.nextFloat()) * dp }
                else -> { avx[k] = (-3f + 6f * rnd.nextFloat()) * dp; avy[k] = (-7f + 4f * rnd.nextFloat()) * dp }
            }
        }
    }

    // ------------------------------------------------------------------ couleurs

    /** Teinte pastel d'une bulle (mêmes six familles que l'ancienne version). Résultat dans hr/hg/hb. */
    private fun tint(hue: Float) {
        when ((hue * 6f + 0.5f).toInt() % 6) {
            0 -> { hr = 1.00f; hg = 0.70f; hb = 0.73f }
            1 -> { hr = 1.00f; hg = 0.85f; hb = 0.69f }
            2 -> { hr = 0.73f; hg = 1.00f; hb = 0.79f }
            3 -> { hr = 0.70f; hg = 0.85f; hb = 1.00f }
            4 -> { hr = 0.84f; hg = 0.73f; hb = 1.00f }
            else -> { hr = 1.00f; hg = 0.73f; hb = 0.88f }
        }
    }

    private fun hsv(hh: Float, s: Float, v: Float) {
        val x = (hh - kotlin.math.floor(hh)) * 6f
        val f = x - kotlin.math.floor(x)
        val p = v * (1f - s); val q = v * (1f - s * f); val t = v * (1f - s * (1f - f))
        when (x.toInt() % 6) {
            0 -> { hr = v; hg = t; hb = p }
            1 -> { hr = q; hg = v; hb = p }
            2 -> { hr = p; hg = v; hb = t }
            3 -> { hr = p; hg = q; hb = v }
            4 -> { hr = t; hg = p; hb = v }
            else -> { hr = v; hg = p; hb = q }
        }
    }
}
