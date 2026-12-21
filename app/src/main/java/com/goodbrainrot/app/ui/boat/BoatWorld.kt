package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// « Turbo Glisse » (démo) — simulation.
//
// Le bateau avance tout seul. Rien d'appuyé : tout droit (avec une aide d'alignement réglable).
// Commandes par défaut : un côté de l'écran appuyé = virage normal (accroché, sans glisse ni saut) ;
// double tape tenu sur un côté = petit saut, le bateau se met de travers et glisse en arc de ce côté ; plus la
// glissade dure, plus le turbo se charge (trois paliers) ; relâcher déclenche le turbo du palier atteint.
// Mode « glisse seule » (option) : tout appui est une glissade.
// Manette (défaut) : croix gauche / droite (virage normal, montée en douceur), bouton Glisser tenu = petit saut puis
// glissade du côté appuyé sur la croix (la croix resserre ou élargit l'arc), lâcher = turbo ; bouton Plonger = le
// bateau passe ~1,5 s juste sous la surface : il file sous les barrières flottantes et ramasse les perles.
// Le banc de sable des bords freine, la ligne de bouées renvoie vers le chenal : on n'est jamais bloqué.
//
// Tout tourne sur le fil OpenGL (step appelé une fois par image) ; l'écran ne fait qu'écrire [input] et
// lire quelques champs @Volatile pour l'affichage. Aucune allocation par image.
// ===========================================================================
internal class BoatWorld {
    companion object {
        const val MAXP = 2000
        const val MAXS = 240
        const val MAXW = 120
        /** Couleurs des paliers de turbo (0 = pas encore chargé) : blanc, vert citron, or, rose vif. */
        val LEVEL_COL = floatArrayOf(1f, 1f, 1f, 0.55f, 1f, 0.35f, 1f, 0.84f, 0.18f, 1f, 0.36f, 0.80f)
        private const val TWO_PI = (2.0 * PI).toFloat()
        fun wrap(a: Float): Float { var v = a; while (v > PI) v -= TWO_PI; while (v < -PI) v += TWO_PI; return v }
    }

    private val rnd = java.util.Random(11)
    private val tu = BoatTuning

    /** Côté appuyé : -1 gauche, +1 droite, 0 rien. Écrit par l'écran. */
    @Volatile var input = 0
    /** L'appui en cours est un double tape tenu (demande de glissade ; ignoré en mode « glisse seule »). */
    @Volatile var inputDrift = false
    @Volatile var paused = false
    /** Appui sur le bouton Plonger (posé par l'écran, consommé par la simulation). */
    @Volatile var diveRequest = false
    /** Demande de remise au départ (posée par l'écran, appliquée par le fil de rendu). */
    @Volatile var resetRequested = false
    var time = 0f; private set

    // --- bateau -----------------------------------------------------------------
    var x = 0f; private set
    var z = 0f; private set
    var y = 0f; private set
    /** Cap de barre (là où le bateau « veut » aller) et cap de la trajectoire (en retard : c'est la glisse). */
    private var sHead = 0f
    var vHead = 0f; private set
    private var slew = 0f; private var slewV = 0f
    var yaw = 0f; private set
    var pitch = 0f; private set
    var roll = 0f; private set
    var speed = 0f; private set
    private var hopU = -1f; private var hopY = 0f
    var driftDir = 0; private set
    private var driftT = 0f
    @Volatile var level = 0; private set
    /** Charge du turbo, 0..3 (pour la jauge). */
    @Volatile var charge = 0f; private set
    private var boostLeft = 0f; private var boostDur = 1f; private var boostAmp = 0f
    /** Turbo en cours, 0..1 (1 = pleine poussée du palier 3). */
    @Volatile var boost = 0f; private set
    var boostLevel = 0; private set
    private var regrip = 0f; private var bumpCd = 0f
    /** Virage normal en cours, -1..1 (même signe que [driftDir]) : suit l'appui avec un peu de douceur. */
    var steerIn = 0f; private set
    private var autoDrift = false
    private var tauCur = 0.1f
    private var idx = 0
    private var startT = 1.4f
    /** Éclair de passage de palier (1 → 0). */
    var flash = 0f; private set
    var flashLevel = 0; private set
    val airborne: Boolean get() = hopU >= 0f
    /** Hélice (angle) et temps d'ombre : animations du modèle. */
    var prop = 0f; private set
    /** Saut en cours : hauteur relative (1 = saut de glissade ; plus haut pour un rebond sur barrière ou une sortie de plongée). */
    private var hopScale = 1f
    /** Manette : bouton Glisser déjà « consommé » par un saut (il faut le relâcher pour en refaire un). */
    private var driftArmed = false
    /** Manette : la croix resserre (< 1) ou élargit (> 1) l'arc de la glissade. */
    private var driftMod = 1f
    /** Manette : consigne de virage avant la courbe de réponse (rampe linéaire). */
    private var steerRaw = 0f
    /** Pilote auto : côté de la croix et bouton Glisser qu'il tient (affichage seulement). */
    @Volatile var autoShowSide = 0
    @Volatile var autoShowDrift = false
    /** Petit coup de grand-angle au déclenchement d'un turbo (degrés, s'éteint vite). */
    private var fovKick = 0f

    // --- plongée -----------------------------------------------------------------
    /** Avancement de la plongée 0..1 (-1 : en surface). */
    private var diveU = -1f
    private var diveCdLeft = 0f
    /** Immersion 0..1 (1 = au fond de la plongée) : rendu, caméra, sons. */
    @Volatile var sub = 0f; private set
    val diving: Boolean get() = diveU >= 0f
    /** Début de plongée (le premier quart) : le bouton Plonger s'enfonce sous le pilote auto. */
    val diveFresh: Boolean get() = diveU in 0f..0.25f
    /** Bouton Plonger : 1 = prêt ; pendant la plongée 0 ; puis se recharge de 0 à 1. */
    @Volatile var diveReady = 1f; private set
    /** Distance (m) de la prochaine barrière qui barre la route du bateau (9999 : aucune en vue). */
    @Volatile var barrierAhead = 9999f; private set
    /** Incrémentés à chaque barrière passée dessous / percutée (l'écran s'en sert pour l'aide). */
    @Volatile var underToken = 0; private set
    @Volatile var bonkToken = 0; private set
    private var autoDive = false
    private var prevIdx = 0

    // --- tours ------------------------------------------------------------------
    @Volatile var lap = 0; private set
    @Volatile var lapTime = 0f; private set
    @Volatile var bestLap = 0f
    @Volatile var lastLap = 0f; private set
    /** Incrémenté à chaque tour bouclé (l'écran s'en sert pour son petit bandeau). */
    @Volatile var lapToken = 0; private set
    @Volatile var lastWasBest = false; private set
    private var cp1 = false; private var cp2 = false; private var prevProg = 0f
    private var statBumps = 0; private var statSand = 0f; private var statBoosts = 0; private var statDrifts = 0
    private var statDives = 0; private var statUnder = 0; private var statBonks = 0

    // --- à ramasser : étoiles de mer dorées (par tour) et bulles turbo ------------
    val pk = BoatPickups
    /** Étoile encore sur l'eau. */
    val starOn = BooleanArray(BoatPickups.STAR_MAX)
    /** Instant du ramassage (petit « pop » qui grossit et s'envole). */
    val starPopT = FloatArray(BoatPickups.STAR_MAX)
    /** Étoiles ramassées pendant ce tour, total du tour précédent, record de la séance. */
    @Volatile var stars = 0; private set
    @Volatile var lastStars = 0; private set
    @Volatile var bestStars = 0; private set
    @Volatile var lastStarsBest = false; private set
    /** Bulle présente (0) ou secondes avant sa réapparition. */
    val bubWait = FloatArray(BoatPickups.BUB_MAX)
    val bubPopT = FloatArray(BoatPickups.BUB_MAX)
    private var starChain = 0; private var starChainT = 0f
    /** Perles encore sous l'eau, instant du ramassage, compteurs (comme les étoiles). */
    val pearlOn = BooleanArray(BoatPickups.PEARL_MAX)
    val pearlPopT = FloatArray(BoatPickups.PEARL_MAX)
    @Volatile var pearls = 0; private set
    @Volatile var lastPearls = 0; private set
    @Volatile var lastPearlsBest = false; private set
    @Volatile var bestPearls = 0; private set
    private var pearlChain = 0; private var pearlChainT = 0f

    // --- caméra -----------------------------------------------------------------
    var camX = 0f; private set
    var camY = 3f; private set
    var camZ = 0f; private set
    var tgtX = 0f; private set
    var tgtY = 1f; private set
    var tgtZ = 0f; private set
    var camRoll = 0f; private set
    var camFov = 0f; private set
    private var camHead = 0f; private var camSide = 0f; private var camInit = false

    // --- gouttes ----------------------------------------------------------------
    val pX = FloatArray(MAXP); val pY = FloatArray(MAXP); val pZ = FloatArray(MAXP)
    private val pVx = FloatArray(MAXP); private val pVy = FloatArray(MAXP); private val pVz = FloatArray(MAXP)
    val pLife = FloatArray(MAXP); val pTtl = FloatArray(MAXP); val pSize = FloatArray(MAXP)
    val pR = FloatArray(MAXP); val pG = FloatArray(MAXP); val pB = FloatArray(MAXP); val pGlow = FloatArray(MAXP)
    private var pNext = 0

    // --- tampons d'écume à déposer dans la carte d'écume (lus par le rendu après step) -------------
    val sX = FloatArray(MAXS); val sZ = FloatArray(MAXS); val sR = FloatArray(MAXS); val sA = FloatArray(MAXS); val sRing = FloatArray(MAXS)
    var stampN = 0; private set

    // --- points du sillage en V -------------------------------------------------
    private val wX = FloatArray(MAXW); private val wZ = FloatArray(MAXW)
    private val wVx = FloatArray(MAXW); private val wVz = FloatArray(MAXW); private val wAge = FloatArray(MAXW) { 99f }
    private var wNext = 0; private var wAcc = 0f
    private var ringT = 9f; private var ringX = 0f; private var ringZ = 0f

    init { BoatTrack.ensure(); BoatPickups.ensure(); reset() }

    /** Remet toutes les étoiles sur l'eau (départ et chaque nouveau tour). */
    private fun respawnStars() {
        for (i in 0 until BoatPickups.STAR_MAX) { starOn[i] = i < pk.starN; starPopT[i] = -9f }
        stars = 0
        for (i in 0 until BoatPickups.PEARL_MAX) { pearlOn[i] = i < pk.pearlN; pearlPopT[i] = -9f }
        pearls = 0
    }

    fun reset() {
        respawnStars(); lastStars = 0; lastPearls = 0
        diveU = -1f; diveCdLeft = 0f; sub = 0f; diveReady = 1f; diveRequest = false; hopScale = 1f; driftArmed = false; driftMod = 1f
        steerRaw = 0f; fovKick = 0f; prevIdx = 0; barrierAhead = 9999f
        for (i in 0 until BoatPickups.BUB_MAX) { bubWait[i] = 0f; bubPopT[i] = -9f }
        idx = 0
        x = BoatTrack.px[0]; z = BoatTrack.pz[0]
        sHead = BoatTrack.heading(0); vHead = sHead; slew = 0f; slewV = 0f; yaw = sHead
        speed = 0f; hopU = -1f; hopY = 0f; driftDir = 0; driftT = 0f; level = 0; charge = 0f; steerIn = 0f; autoDrift = false
        boostLeft = 0f; boost = 0f; startT = 1.4f; lap = 0; lapTime = 0f; lastLap = 0f
        cp1 = false; cp2 = false; prevProg = 0f; camInit = false
        for (i in 0 until MAXP) pTtl[i] = 0f
        for (i in 0 until MAXW) wAge[i] = 99f
    }

    private fun rf(): Float = rnd.nextFloat()

    private fun smooth(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // ------------------------------------------------------------------ pas de simulation
    fun step(dtIn: Float) {
        val dt = if (dtIn > 0.05f) 0.05f else dtIn
        stampN = 0
        if (resetRequested) { resetRequested = false; reset() }
        if (paused || dt <= 0f) return
        time += dt
        val n = BoatTrack.n
        val cruise = tu.cruise
        idx = BoatTrack.nearest(x, z, idx)
        val th = BoatTrack.heading(idx)

        val driftOnly = tu.driftOnly
        // manette : le bouton Glisser seul décide de la glissade, la croix seule de son côté (pilote auto : à l'ancienne)
        val pad = tu.scheme == BoatTuning.PAD && !tu.autopilot
        var want = if (tu.autopilot) autopilot(driftOnly) else input
        // glisse seule : tout appui est une glissade ; sinon le double tape tenu, ou le bouton Glisser de la manette
        val wantDrift = driftOnly || (if (tu.autopilot) autoDrift else inputDrift)
        var wantDive = diveRequest || (tu.autopilot && autoDive)
        diveRequest = false
        // (pilote auto : ce qu'il « appuie », pour que la manette à l'écran le montre)
        if (tu.autopilot) { autoShowSide = want; autoShowDrift = autoDrift } else if (autoShowSide != 0 || autoShowDrift) { autoShowSide = 0; autoShowDrift = false }
        if (startT > 0f) { startT -= dt; want = 0; wantDive = false; if (startT <= 0f) BoatSound.go() }
        regrip -= dt; bumpCd -= dt

        // --- plongée : un appui suffit (si le bouton est rechargé) ; elle dure [BoatTuning.diveT]
        if (wantDive && diveU < 0f && diveCdLeft <= 0f) startDive()
        if (diveU >= 0f) {
            diveU += dt / max(tu.diveT, 0.3f)
            if (diveU >= 1f) { diveU = -1f; surface() }
        } else if (diveCdLeft > 0f) diveCdLeft = max(0f, diveCdLeft - dt)
        sub = if (diveU >= 0f) diveProfile(diveU) else 0f
        diveReady = if (diveU >= 0f) 0f else 1f - diveCdLeft / max(tu.diveCd, 0.05f)

        // --- dérapage : relâcher déclenche le turbo, appuyer lance le petit saut
        if (pad) {
            if (driftDir != 0 && !wantDrift) release(true)
            if (wantDrift && driftDir == 0 && diveU < 0f && regrip <= 0f && startT <= 0f) {
                // côté déjà choisi : saut + glissade tout de suite ; sinon petit saut d'attente, la glissade part dès que
                // la croix donne un côté (sans relâcher le bouton)
                if (want != 0) { startDrift(want, hopU < 0f); driftArmed = true }
                else if (!driftArmed) { driftArmed = true; if (hopU < 0f) hop(1f) }
            }
            if (!wantDrift) driftArmed = false
        } else {
            if (driftDir != 0 && (want != driftDir || !wantDrift)) release(true)
            if (driftDir == 0 && want != 0 && wantDrift && hopU < 0f && regrip <= 0f && diveU < 0f) startDrift(want, true)
        }
        if (pad) {
            // croix (tout ou rien) : rampe linéaire ~0,16 s puis courbe « rapide au début, douce à l'arrivée » — le cap
            // bouge dès la première image (pas de latence ressentie) mais un appui bref ne donne qu'une petite correction ;
            // retour au neutre en ~0,1 s (petit recentrage), et un changement de côté repasse vite par zéro
            val tgt = if (driftDir == 0) want.toFloat() else 0f
            val growing = tgt != 0f && (steerRaw == 0f || (tgt > 0f) == (steerRaw > 0f))
            val step = dt / (if (growing) 0.16f else 0.10f)
            steerRaw = if (steerRaw < tgt) min(tgt, steerRaw + step) else max(tgt, steerRaw - step)
            val a = abs(steerRaw)
            steerIn = (if (steerRaw < 0f) -1f else 1f) * (1f - (1f - a) * (1f - a))
        } else {
            // virage normal : suit l'appui en ~0,1 s (et revient à zéro en glissade ou en mode « glisse seule »)
            val steerT = if (!driftOnly && driftDir == 0) want.toFloat() else 0f
            steerIn += (steerT - steerIn) * min(1f, dt * 9f)
            steerRaw = steerIn
        }
        // manette, en glissade : même côté sur la croix = arc plus serré, côté opposé = arc plus large
        val modT = if (pad && driftDir != 0) (if (want == driftDir) 0.68f else if (want == -driftDir) 1.6f else 1f) else 1f
        driftMod += (modT - driftMod) * min(1f, dt * 7f)

        if (hopU >= 0f) {
            hopU += dt / max(tu.hopT * (0.75f + 0.25f * hopScale), 0.05f)
            if (hopU >= 1f) { hopU = -1f; hopY = 0f; land() } else hopY = tu.hopH * hopScale * 4f * hopU * (1f - hopU)
        }
        val air = hopU >= 0f

        // --- barre
        var omega = 0f
        if (driftDir != 0) {
            val r0 = tu.radius
            val r = max(r0 / (1f + tu.tighten * driftT), r0 * 0.42f) * driftMod
            omega = -driftDir * max(speed, cruise * 0.6f) / r * (if (air) 0.4f else 1f)
            if (!air) {
                driftT += dt
                val c = min(driftT / max(tu.levelT, 0.1f), 3f)
                charge = c
                val lv = c.toInt()
                if (lv > level) { level = lv; levelUp(lv) }
            }
        } else if (startT <= 0f) {
            // aide d'alignement : remet doucement le bateau dans l'axe du chenal (et un peu vers son milieu).
            // Volontairement trop lente pour prendre un virage : tourner, c'est déraper (ou virer normalement).
            val a = tu.assist
            val des = th + (BoatTrack.lateral(x, z, idx) / BoatTrack.HALF_W).coerceIn(-1f, 1f) * 0.22f
            omega = (wrap(des - sHead) * a * 2.2f).coerceIn(-a * 0.30f, a * 0.30f)
            // virage normal : remplace peu à peu l'aide d'alignement ; un peu moins vif à petite vitesse
            val st = abs(steerIn)
            if (st > 0.001f) {
                val rate = tu.turnDeg * (PI.toFloat() / 180f) * min(1f, 0.35f + 0.65f * speed / max(cruise, 1f))
                omega = omega * (1f - st) - steerIn * rate
            }
        }
        // jamais à contresens : au-delà de ~105° d'écart au chenal, le bateau revient de lui-même
        val off = wrap(sHead - th)
        if (abs(off) > 1.85f) {
            if (driftDir != 0) { release(false); android.util.Log.i("BoatGl", "drift cut: wrong way") }
            omega = if (off > 0f) -2.6f else 2.6f
        }
        sHead += omega * dt
        // virage normal : la coque accroche (presque aucune glisse) ; en glissade ou en « glisse seule » : réglage
        // (fondu en ~0,3 s à la sortie d'une glissade, pour que la trajectoire ne fasse pas de cassure)
        val tauT = if (!driftOnly && driftDir == 0) 0.04f + 0.08f * tu.slide else 0.04f + 0.5f * tu.slide
        tauCur = if (driftOnly || tauT > tauCur) tauT else tauCur + (tauT - tauCur) * min(1f, dt * 3.5f)
        val tau = tauCur
        vHead += wrap(sHead - vHead) * (1f - exp(-dt / tau))

        // --- vitesse : croisière, sable, turbo
        val lat0 = BoatTrack.lateral(x, z, idx)
        val sand = smooth(BoatTrack.HALF_W - 0.5f, BoatTrack.HALF_W + BoatTrack.SAND_W, abs(lat0))
        if (boostLeft > 0f) {
            boostLeft -= dt
            boost = if (boostLeft > 0f) boostAmp * min(1f, boostLeft / boostDur * 2.4f) else 0f
        } else boost = 0f
        // (virage normal serré : légère perte de vitesse, jusqu'à 6 %)
        // (sous l'eau : un peu freiné, -10 %)
        val target = if (startT > 0f) 0f else cruise * (1f - 0.42f * sand) * (1f + boost * tu.boostK) * (1f - 0.06f * abs(steerIn)) * (1f - 0.10f * sub)
        val k = if (target > speed) (if (boost > 0f) 6f else 1.5f) else 2.5f
        speed += (target - speed) * min(1f, dt * k)

        x += sin(vHead) * speed * dt
        z += cos(vHead) * speed * dt

        // --- ligne de bouées : renvoie vers le chenal
        prevIdx = idx
        idx = BoatTrack.nearest(x, z, idx)
        barriers()
        val lat = BoatTrack.lateral(x, z, idx)
        val lim = BoatTrack.HALF_W + BoatTrack.SAND_W - 0.7f      // (demi-largeur du bateau)
        if (abs(lat) > lim) {
            val sg = if (lat > 0f) 1f else -1f
            val over = abs(lat) - lim
            x -= -BoatTrack.tz[idx] * sg * over
            z -= BoatTrack.tx[idx] * sg * over
            val des = BoatTrack.heading(idx) + sg * 0.30f      // vers l'intérieur du chenal
            sHead += wrap(des - sHead) * 0.55f
            vHead += wrap(des - vHead) * 0.70f
            if (bumpCd <= 0f) {
                bumpCd = 0.5f; speed *= 0.8f; statBumps++
                android.util.Log.i("BoatGl", "buoy bump")
                if (driftDir != 0) release(false)
                burst(x, 0.3f, z, 30, 4.5f, 4f, 0)
                stamp(x, z, 2.2f, 0.9f, 0f)
                BoatSound.bump()
            }
        }

        // --- tours
        val prog = idx.toFloat() / n
        if (startT <= 0f) lapTime += dt
        if (sand > 0.5f) statSand += dt
        if (prog > 0.30f && prog < 0.45f) cp1 = true
        if (cp1 && prog > 0.62f && prog < 0.78f) cp2 = true
        if (cp1 && cp2 && prevProg > 0.9f && prog < 0.1f) {
            lastLap = lapTime
            lastWasBest = bestLap <= 0f || lapTime < bestLap
            if (lastWasBest) bestLap = lapTime
            lastStars = stars
            lastStarsBest = stars > 0 && stars > bestStars
            if (stars > bestStars) bestStars = stars
            lastPearls = pearls
            lastPearlsBest = pearls > 0 && pearls > bestPearls
            if (pearls > bestPearls) bestPearls = pearls
            val ctl = when (tu.scheme) { BoatTuning.PAD -> "gamepad"; BoatTuning.DRIFT_ONLY -> "drift-only"; else -> "steer+double-tap" }
            android.util.Log.i("BoatGl", "lap ${lap + 1}: ${lastLap} s, starfish $stars/${pk.starN}, pearls $pearls/${pk.pearlN}, boosts $statBoosts, buoy hits $statBumps, sand ${statSand} s, preset ${tu.preset}, autopilot ${tu.autopilot}, controls $ctl, drifts $statDrifts, dives $statDives, under barriers $statUnder, barrier bonks $statBonks")
            statBumps = 0; statSand = 0f; statBoosts = 0; statDrifts = 0; statDives = 0; statUnder = 0; statBonks = 0
            respawnStars()
            lap++; lapTime = 0f; cp1 = false; cp2 = false; lapToken++
            BoatSound.lap(lastWasBest)
        }
        prevProg = prog

        pickups(dt)
        whaleSpouts(dt)

        // --- pose : travers, tangage, roulis, portée par la houle
        // (virage normal : le nez rentre à peine dans le virage, ~4°)
        // (manette : arc resserré = bateau plus en travers ; le nez rentre un peu plus franchement en virage normal)
        val slewT = -driftDir * (tu.slewDeg * PI.toFloat() / 180f) * (1f + 0.25f * min(1f, driftT * tu.tighten)) * (1.6f - 0.6f * driftMod).coerceIn(0.75f, 1.25f) -
            steerIn * (if (pad) 0.10f else 0.07f)
        slewV += ((slewT - slew) * 120f - slewV * 14f) * dt
        slew += slewV * dt
        yaw = sHead + slew
        val fx = sin(yaw); val fz = cos(yaw); val rx = -fz; val rz = fx
        val wy = BoatWaves.height(x, z, time)
        val gx = BoatWaves.slopeX(x, z, time); val gz = BoatWaves.slopeZ(x, z, time)
        val sp = speed / cruise
        val surf = 1f - sub
        var pT = (atan(gx * fx + gz * fz) * 0.85f + 0.03f + 0.06f * sp + boost * 0.22f) * surf + divePitch(diveU)
        if (air) pT += 0.20f * cos(hopU * PI.toFloat())
        // gîte : forte en glissade, plus douce en virage normal (un peu plus marquée à la manette : on sent le virage)
        val rT = -atan(gx * rx + gz * rz) * 0.85f * surf + driftDir * 0.26f * (if (air) 0.5f else 1f) + steerIn * (if (pad) 0.21f else 0.15f) * min(1f, sp)
        val kk = min(1f, dt * 8f)
        pitch += (pT - pitch) * kk; roll += (rT - roll) * kk
        y = (wy * 0.9f + 0.06f * sp) * surf + hopY - tu.diveDepth * sub
        prop += dt * (20f + 60f * sp)
        flash = max(0f, flash - dt * 2.2f)

        effects(dt, fx, fz, rx, rz, sp, air || sub > 0.25f)
        camera(dt, pad)
        BoatSound.update(sp, if (driftDir != 0 && !air) 1f else 0.3f * abs(steerIn), boost, sub)
    }

    // ------------------------------------------------------------------ ramassages
    private var twinkleAcc = 0f

    private fun pickups(dt: Float) {
        val r2 = BoatPickups.STAR_R * BoatPickups.STAR_R
        starChainT -= dt; pearlChainT -= dt
        twinkleAcc += dt
        val twinkle = twinkleAcc > 0.09f
        if (twinkle) twinkleAcc = 0f
        for (i in 0 until pk.starN) {
            if (!starOn[i]) continue
            val dx = pk.sx[i] - x; val dz = pk.sz[i] - z
            val d2 = dx * dx + dz * dz
            if (d2 < r2) {
                starOn[i] = false; starPopT[i] = time; stars++
                starChain = if (starChainT > 0f) min(starChain + 1, 7) else 0
                starChainT = 1.4f
                val wy = wyAt(pk.sx[i], pk.sz[i])
                // éclat doré : étincelles + quelques gouttes
                for (k in 0 until 18) {
                    val a = rf() * TWO_PI; val s = 1.6f + 2.4f * rf()
                    emit(pk.sx[i], wy + 0.4f, pk.sz[i], cos(a) * s + sin(vHead) * speed * 0.5f, 2.5f + 3f * rf(), sin(a) * s + cos(vHead) * speed * 0.5f,
                        0.45f + 0.35f * rf(), 0.05f + 0.05f * rf(), 2, 1f)
                }
                BoatSound.star(starChain)
                android.util.Log.i("BoatGl", "starfish $stars/${pk.starN}")
            } else if (twinkle && d2 < 110f * 110f && rnd.nextInt(5) == 0) {
                // scintillement : on les repère de loin
                val wy = wyAt(pk.sx[i], pk.sz[i])
                emit(pk.sx[i] + (rf() - 0.5f) * 0.9f, wy + 0.25f, pk.sz[i] + (rf() - 0.5f) * 0.9f, 0f, 0.7f + 0.5f * rf(), 0f,
                    0.35f + 0.25f * rf(), 0.07f + 0.05f * rf(), 2, 1f)
            }
        }
        // perles : seulement en plongée ; vues d'en haut, de petites bulles montent au-dessus d'elles
        val q2 = BoatPickups.PEARL_R * BoatPickups.PEARL_R
        for (i in 0 until pk.pearlN) {
            if (!pearlOn[i]) continue
            val dx = pk.qx[i] - x; val dz = pk.qz[i] - z
            val d2 = dx * dx + dz * dz
            if (sub > 0.3f && d2 < q2) {
                pearlOn[i] = false; pearlPopT[i] = time; pearls++
                pearlChain = if (pearlChainT > 0f) min(pearlChain + 1, 7) else 0
                pearlChainT = 1.6f
                val wy = wyAt(pk.qx[i], pk.qz[i])
                // gerbe nacrée : étincelles roses et blanches qui jaillissent de la surface + bulles
                for (k in 0 until 30) {
                    val a = rf() * TWO_PI; val s = 1.2f + 2.6f * rf()
                    emit(pk.qx[i], wy + 0.1f, pk.qz[i], cos(a) * s + sin(vHead) * speed * 0.4f, 3f + 4f * rf(), sin(a) * s + cos(vHead) * speed * 0.4f,
                        0.5f + 0.4f * rf(), 0.05f + 0.06f * rf(), if (k % 3 == 0) 0 else 3, 1f)
                }
                for (k in 0 until 16) emit(pk.qx[i] + (rf() - 0.5f) * 1.4f, wy + 0.03f, pk.qz[i] + (rf() - 0.5f) * 1.4f, 0f, 1.2f + 1.4f * rf(), 0f,
                    0.3f + 0.2f * rf(), 0.05f + 0.05f * rf(), 0, 0f)
                stamp(pk.qx[i], pk.qz[i], 1.3f, 0.8f, 1f)
                BoatSound.pearl(pearlChain)
                android.util.Log.i("BoatGl", "pearl $pearls/${pk.pearlN}")
            } else if (twinkle && d2 < 100f * 100f && rnd.nextInt(3) == 0) {
                emit(pk.qx[i] + (rf() - 0.5f) * 0.8f, wyAt(pk.qx[i], pk.qz[i]) + 0.02f, pk.qz[i] + (rf() - 0.5f) * 0.8f, 0f, 0.6f + 0.6f * rf(), 0f,
                    0.28f + 0.2f * rf(), 0.045f + 0.04f * rf(), 0, 0f)
            }
        }
        val b2 = BoatPickups.BUB_R * BoatPickups.BUB_R
        for (i in 0 until pk.bubN) {
            if (bubWait[i] > 0f) { bubWait[i] = max(0f, bubWait[i] - dt); continue }
            val dx = pk.bx[i] - x; val dz = pk.bz[i] - z
            if (dx * dx + dz * dz < b2) {
                bubWait[i] = BoatPickups.BUB_RESPAWN; bubPopT[i] = time
                val by = wyAt(pk.bx[i], pk.bz[i]) + BoatPickups.BUB_Y
                // la bulle éclate : couronne de gouttelettes irisées + étincelles du palier 3
                for (k in 0 until 26) {
                    val a = k * TWO_PI / 26f
                    emit(pk.bx[i] + cos(a) * 0.9f, by, pk.bz[i] + sin(a) * 0.9f, cos(a) * 4f + sin(vHead) * speed * 0.6f, 1.5f + 2f * rf(), sin(a) * 4f + cos(vHead) * speed * 0.6f,
                        0.4f + 0.3f * rf(), 0.04f + 0.04f * rf(), 3, if (k % 2 == 0) 1f else 0f)
                }
                // même poussée que le turbo de palier 3, en un peu plus long
                boostAmp = 1f; boostDur = tu.bubbleT; boostLeft = boostDur; boostLevel = 3
                boost = boostAmp; flash = 1f; flashLevel = 3; statBoosts++; fovKick = 7f
                BoatSound.bubble()
                android.util.Log.i("BoatGl", "turbo bubble $i")
            }
        }
    }

    /** Une perle juste devant, presque dans l'axe (pilote automatique). */
    private fun pearlAhead(): Boolean {
        val fx = sin(vHead); val fz = cos(vHead)
        for (i in 0 until pk.pearlN) {
            if (!pearlOn[i]) continue
            val dx = pk.qx[i] - x; val dz = pk.qz[i] - z
            val f = dx * fx + dz * fz
            if (f > 2f && f < 7f && abs(dx * fz - dz * fx) < 2.2f) return true
        }
        return false
    }

    /** Bulle la plus proche devant le bateau (index) si elle est à portée, sinon -1 (pour le pilote automatique). */
    private fun bubbleAhead(): Int {
        var best = -1; var bd = 45f * 45f
        val fx = sin(vHead); val fz = cos(vHead)
        for (i in 0 until pk.bubN) {
            if (bubWait[i] > 0f) continue
            val dx = pk.bx[i] - x; val dz = pk.bz[i] - z
            val d2 = dx * dx + dz * dz
            if (d2 < bd && dx * fx + dz * fz > 4f) { bd = d2; best = i }
        }
        return best
    }

    private fun startDrift(dir: Int, withHop: Boolean) {
        driftDir = dir; driftT = 0f; level = 0; charge = 0f; statDrifts++; driftMod = 1f
        android.util.Log.i("BoatGl", "drift start ${if (dir < 0) "left" else "right"}")
        if (withHop) hop(1f)
    }

    /** Petit saut (glissade, attente de la manette, rebond sur une barrière, sortie de plongée). */
    private fun hop(scale: Float) {
        if (tu.hopH <= 0.02f) return
        hopU = 0f; hopScale = scale
        burst(x, 0.2f, z, 50, 3.2f, 3.2f, 0)
        stamp(x, z, 1.5f, 0.7f, 1f)
        BoatSound.hop()
    }

    // ------------------------------------------------------------------ plongée
    /** Immersion selon l'avancement : descente ~20 %, palier (petit roulis de houle), remontée ~20 %. */
    private fun diveProfile(u: Float): Float = when {
        u < 0.20f -> smooth(0f, 0.20f, u)
        u > 0.80f -> 1f - smooth(0.80f, 1f, u)
        else -> 1f - 0.04f * sin((u - 0.2f) / 0.6f * PI.toFloat())
    }

    /** Tangage de la plongée : nez qui pique à la descente, qui se relève à la remontée. */
    private fun divePitch(u: Float): Float = when {
        u < 0f -> 0f
        u < 0.22f -> -0.42f * sin(u / 0.22f * PI.toFloat())
        u > 0.76f -> 0.50f * sin((u - 0.76f) / 0.24f * PI.toFloat())
        else -> -0.03f
    }

    private fun startDive() {
        // une glissade en cours rapporte son turbo (on ne perd jamais une charge en plongeant)
        if (driftDir != 0) release(true)
        hopU = -1f; hopY = 0f; diveU = 0f; statDives++
        burst(x, 0.2f, z, 90, 3.6f, 4.8f, 0)
        for (i in 0 until 26) {
            val a = i * TWO_PI / 26f
            emit(x + cos(a) * 1.0f, 0.2f, z + sin(a) * 1.0f, cos(a) * 2.6f + sin(vHead) * speed * 0.5f, 2.2f + 1.6f * rf(), sin(a) * 2.6f + cos(vHead) * speed * 0.5f,
                0.5f + 0.3f * rf(), 0.30f + 0.2f * rf(), 0, 2f)
        }
        ringT = 0f; ringX = x; ringZ = z
        stamp(x, z, 2.0f, 1.0f, 1f)
        BoatSound.diveIn()
        android.util.Log.i("BoatGl", "dive")
    }

    private fun surface() {
        diveCdLeft = tu.diveCd
        burst(x, 0.25f, z, 120, 4.2f, 6.2f, 0)
        ringT = 0f; ringX = x; ringZ = z
        stamp(x, z, 2.2f, 1.0f, 1f)
        hop(1.35f)
        BoatSound.diveOut()
    }

    // ------------------------------------------------------------------ barrières flottantes
    /** Écart signé (en échantillons) de [a] à [b] sur la boucle, dans [-n/2, n/2). */
    private fun idxDelta(a: Int, b: Int): Int { val n = BoatTrack.n; return ((a - b) % n + n + n / 2) % n - n / 2 }

    private fun barriers() {
        var ahead = 9999f
        val lat = BoatTrack.lateral(x, z, idx)
        for (b in 0 until pk.barN) {
            val bi = pk.barIdx[b]
            val d0 = idxDelta(prevIdx, bi); val d1 = idxDelta(idx, bi)
            if (d0 < 0 && d1 >= 0 && d1 - d0 < 40) {
                val l = BoatTrack.lateral(x, z, bi)
                // (le bateau fait ~1,7 m de large ; un peu d'indulgence sur les bords)
                if (l > pk.barL0[b] - 0.8f && l < pk.barL1[b] + 0.8f) {
                    // (indulgent : une plongée commencée, même au tout dernier moment, passe dessous)
                    if (diveU >= 0f) passUnder() else bonk()
                }
            }
            // prochaine barrière qui barre la route (aide, pulsation du bouton, pilote auto)
            if (d1 < 0 && lat > pk.barL0[b] - 1.2f && lat < pk.barL1[b] + 1.2f) {
                val d = -d1 * BoatTrack.STEP
                if (d < ahead) ahead = d
            }
        }
        barrierAhead = ahead
    }

    private fun passUnder() {
        statUnder++; underToken++
        // remous de bulles au-dessus du bateau, sous la barrière
        for (k in 0 until 24) emit(x + (rf() - 0.5f) * 2.4f, wyAt(x, z) + 0.05f, z + (rf() - 0.5f) * 2.4f, sin(vHead) * speed * 0.3f, 1.5f + 2f * rf(), cos(vHead) * speed * 0.3f,
            0.3f + 0.3f * rf(), 0.05f + 0.05f * rf(), 0, 0f)
        BoatSound.under()
        android.util.Log.i("BoatGl", "barrier passed under")
    }

    private fun bonk() {
        statBonks++; bonkToken++
        if (driftDir != 0) release(false)
        speed *= 0.55f
        burst(x, 0.4f, z, 80, 5f, 5f, 0)
        stamp(x, z, 2.2f, 0.9f, 0f)
        // le bateau rebondit par-dessus le boudin (pas d'arrêt net : juste ralenti)
        hop(2.1f)
        BoatSound.bump()
        android.util.Log.i("BoatGl", "barrier bonk")
    }

    private fun land() {
        burst(x, 0.15f, z, 110, 5f, 4.2f, 0)
        // couronne d'embruns de la retombée
        for (i in 0 until 22) {
            val a = i * TWO_PI / 22f + rf() * 0.3f; val o = 2.2f + 1.6f * rf()
            emit(x + cos(a) * 0.9f, 0.2f, z + sin(a) * 0.9f, cos(a) * o + sin(vHead) * speed * 0.7f, 1.0f + 1.2f * rf(), sin(a) * o + cos(vHead) * speed * 0.7f,
                0.45f + 0.25f * rf(), 0.34f + 0.2f * rf(), 0, 2f)
        }
        ringT = 0f; ringX = x; ringZ = z
        stamp(x, z, 1.6f, 1f, 0f)
        BoatSound.land()
    }

    private fun levelUp(lv: Int) {
        flash = 1f; flashLevel = lv
        burst(x, 0.5f, z, 60 + lv * 20, 5f, 5f, lv)
        BoatSound.level(lv)
    }

    /** Fin de glissade ; [reward] : donne le turbo du palier atteint. */
    private fun release(reward: Boolean) {
        if (reward && level >= 1) {
            val f = when (level) { 1 -> 0.55f; 2 -> 0.8f; else -> 1f }
            boostAmp = f; boostDur = tu.boostT * (0.5f + 0.5f * f); boostLeft = boostDur; boostLevel = level
            boost = boostAmp
            flash = 1f; flashLevel = level; fovKick = 4f + 2.5f * level
            BoatSound.boost(level); statBoosts++
            android.util.Log.i("BoatGl", "drift release: turbo level $level")
        }
        driftDir = 0; driftT = 0f; level = 0; charge = 0f; regrip = 0.07f
    }

    /** Pilote automatique. En virage normal + double tape ([driftOnly] faux) : vire normalement dans les courbes
     *  douces et ne dérape (avec [autoDrift]) que lorsque l'écart devient grand. */
    private fun autopilot(driftOnly: Boolean): Int {
        val n = BoatTrack.n
        val la = (idx + ((9f + speed * 0.55f) / BoatTrack.STEP).toInt()) % n
        var err = wrap(atan2(BoatTrack.px[la] - x, BoatTrack.pz[la] - z) - vHead)
        // une bulle turbo droit devant : il va la chercher
        val b = bubbleAhead()
        if (b >= 0) {
            val eb = wrap(atan2(pk.bx[b] - x, pk.bz[b] - z) - vHead)
            if (abs(eb) < 0.6f) err = eb
        }
        // plonge juste avant une barrière qui barre la route, ou au-dessus d'un collier de perles
        autoDive = barrierAhead < 8f + speed * 0.30f || pearlAhead()
        if (driftDir != 0) return if (err * -driftDir > 0.05f) driftDir else 0
        if (driftOnly) return if (abs(err) > 0.17f) (if (err > 0f) -1 else 1) else 0
        autoDrift = abs(err) > 0.42f
        return if (abs(err) > 0.05f) (if (err > 0f) -1 else 1) else 0
    }

    // ------------------------------------------------------------------ caméra de poursuite
    private fun camera(dt: Float, pad: Boolean) {
        if (!camInit) { camHead = vHead; camSide = 0f; camInit = true }
        camHead += wrap(vHead - camHead) * (1f - exp(-dt * 4.2f))
        camSide += (driftDir + (if (pad) 0.5f else 0.35f) * steerIn - camSide) * min(1f, dt * 3.5f)
        val fx = sin(camHead); val fz = cos(camHead); val rx = -fz; val rz = fx
        val dist = 8.4f + boost * 2.4f
        val cx = x - fx * dist - rx * camSide * 1.1f
        val cz = z - fz * dist - rz * camSide * 1.1f
        camX = cx; camZ = cz
        val wy = BoatWaves.height(cx, cz, time)
        // (en plongée : la caméra monte un peu pour voir le bateau à travers l'eau)
        camY += ((3.5f + boost * 0.3f + wy * 0.5f * (1f - sub) + hopY * 0.35f + 1.1f * sub) - camY) * min(1f, dt * 5f)
        tgtX = x + fx * 7.5f + rx * camSide * 2.4f
        tgtZ = z + fz * 7.5f + rz * camSide * 2.4f
        tgtY = 1.0f + y * 0.5f
        camRoll += (camSide * 0.075f - camRoll) * min(1f, dt * 4f)
        fovKick *= exp(-dt * 4.5f)
        camFov += (boost * 12f + fovKick - camFov) * min(1f, dt * 8f)
    }

    // ------------------------------------------------------------------ gouttes, écume, sillage
    private fun emit(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, ttl: Float, size: Float, lv: Int, glow: Float) {
        val i = pNext; pNext = (pNext + 1) % MAXP
        pX[i] = x; pY[i] = y; pZ[i] = z; pVx[i] = vx; pVy[i] = vy; pVz[i] = vz
        pLife[i] = 0f; pTtl[i] = ttl; pSize[i] = size; pGlow[i] = glow
        val k = lv * 3
        val w = if (lv == 0) 1f else 0.35f + 0.3f * rf()     // part de blanc dans la couleur du palier
        pR[i] = LEVEL_COL[k] + (1f - LEVEL_COL[k]) * w
        pG[i] = LEVEL_COL[k + 1] + (1f - LEVEL_COL[k + 1]) * w
        pB[i] = LEVEL_COL[k + 2] + (1f - LEVEL_COL[k + 2]) * w
    }

    private fun burst(cx: Float, cy: Float, cz: Float, count: Int, out: Float, up: Float, lv: Int) {
        for (i in 0 until count) {
            val a = rf() * TWO_PI; val s = out * (0.45f + 0.75f * rf())
            emit(cx + cos(a) * 0.8f, cy, cz + sin(a) * 0.8f,
                cos(a) * s + sin(vHead) * speed * 0.6f, up * (0.5f + 0.8f * rf()), sin(a) * s + cos(vHead) * speed * 0.6f,
                0.55f + 0.5f * rf(), 0.03f + 0.06f * rf(), lv, if (lv > 0 && i % 3 == 0) 1f else 0f)
        }
    }

    private fun stamp(x: Float, z: Float, r: Float, a: Float, ring: Float) {
        if (stampN >= MAXS) return
        val i = stampN++
        sX[i] = x; sZ[i] = z; sR[i] = r; sA[i] = a; sRing[i] = ring
    }

    private var bowAcc = 0f; private var driftAcc = 0f; private var tailAcc = 0f; private var steerAcc = 0f
    private var puffD = 0f; private var puffT = 0f; private var puffS = 0f; private var fizzAcc = 0f

    private fun effects(dt: Float, fx: Float, fz: Float, rx: Float, rz: Float, sp: Float, air: Boolean) {
        val vx = sin(vHead) * speed; val vz = cos(vHead) * speed
        val stx = x - fx * 1.55f; val stz = z - fz * 1.55f
        if (!air && sp > 0.08f) {
            // remous de l'hélice : la traînée blanche derrière le bateau
            stamp(stx - fx * 0.5f, stz - fz * 0.5f, 0.62f + 0.22f * sp + boost * 0.7f, (13f * sp + 14f * boost) * dt, 0f)
            // étrave : deux gerbes
            bowAcc += dt * (170f * sp + 120f * boost)
            while (bowAcc >= 1f) {
                bowAcc -= 1f
                val side = if (rnd.nextBoolean()) 1f else -1f
                emit(x + fx * 1.25f + rx * side * 0.45f, 0.15f + wyAt(x + fx * 1.25f, z + fz * 1.25f), z + fz * 1.25f + rz * side * 0.45f,
                    vx * 0.55f + rx * side * (2.4f + 2.6f * rf()), 1.6f + 2.8f * rf() + 2f * boost, vz * 0.55f + rz * side * (2.4f + 2.6f * rf()),
                    0.40f + 0.35f * rf(), 0.022f + 0.04f * rf(), 0, 0f)
            }
            // bras du V : deux points par pas, qui s'écartent
            wAcc += dt
            if (wAcc > 0.055f) {
                wAcc = 0f
                for (s in -1..1 step 2) {
                    val i = wNext; wNext = (wNext + 1) % MAXW
                    wX[i] = x + fx * 0.7f + rx * s * 0.75f; wZ[i] = z + fz * 0.7f + rz * s * 0.75f
                    val o = 2.6f + 0.13f * speed
                    wVx[i] = rx * s * o; wVz[i] = rz * s * o; wAge[i] = 0f
                }
            }
        }
        val life = 2.6f
        for (i in 0 until MAXW) {
            if (wAge[i] >= life) continue
            wAge[i] += dt
            wX[i] += wVx[i] * dt; wZ[i] += wVz[i] * dt
            val d = 1f - dt * 0.9f; wVx[i] *= d; wVz[i] *= d
            val u = wAge[i] / life
            stamp(wX[i], wZ[i], 0.34f + 0.5f * u, 2.6f * (1f - u) * dt, 0f)
        }
        // glissade : grande gerbe du côté extérieur, à la couleur du palier
        if (driftDir != 0 && !air) {
            val ox = -driftDir * rx; val oz = -driftDir * rz
            driftAcc += dt * (640f + 140f * level)
            while (driftAcc >= 1f) {
                driftAcc -= 1f
                val back = 0.2f + 1.3f * rf()
                emit(x - fx * back + ox * 0.6f, 0.12f + wyAt(x, z), z - fz * back + oz * 0.6f,
                    vx * 0.35f + ox * (3.5f + 5f * rf()), 2.6f + 4.4f * rf(), vz * 0.35f + oz * (3.5f + 5f * rf()),
                    0.5f + 0.45f * rf(), 0.025f + 0.05f * rf(), level, if (level > 0 && rnd.nextInt(4) == 0) 1f else 0f)
            }
            // voile d'embruns : des bouffées douces et nombreuses, qui se recouvrent, à la couleur du palier
            puffD += dt * (150f + 40f * level)
            while (puffD >= 1f) {
                puffD -= 1f
                val back = -0.2f + 1.7f * rf()
                emit(x - fx * back + ox * 0.7f, 0.2f + wyAt(x, z), z - fz * back + oz * 0.7f,
                    vx * 0.45f + ox * (2.2f + 3.4f * rf()), 0.7f + 1.5f * rf(), vz * 0.45f + oz * (2.2f + 3.4f * rf()),
                    0.45f + 0.40f * rf(), 0.28f + 0.26f * rf(), level, 2f)
            }
            stamp(x - fx * 0.9f + ox * 1.5f, z - fz * 0.9f + oz * 1.5f, 1.1f, 4.2f * dt, 0f)
        }
        // virage normal : petite gerbe et liseré d'écume du côté extérieur (le sillage courbe fait le reste)
        val st = abs(steerIn)
        if (driftDir == 0 && !air && st > 0.15f && sp > 0.3f) {
            val sg = if (steerIn > 0f) 1f else -1f
            val ox = -sg * rx; val oz = -sg * rz
            steerAcc += dt * 150f * st * sp
            while (steerAcc >= 1f) {
                steerAcc -= 1f
                val back = 0.1f + 1.2f * rf()
                emit(x - fx * back + ox * 0.55f, 0.12f + wyAt(x, z), z - fz * back + oz * 0.55f,
                    vx * 0.45f + ox * (1.6f + 2.4f * rf()), 1.4f + 2.2f * rf(), vz * 0.45f + oz * (1.6f + 2.4f * rf()),
                    0.40f + 0.30f * rf(), 0.022f + 0.04f * rf(), 0, 0f)
            }
            stamp(x - fx * 1.1f + ox * 0.9f, z - fz * 1.1f + oz * 0.9f, 0.8f, 2.2f * st * dt, 0f)
        }
        // plongée : traînée d'écume pétillante à la surface, au-dessus du bateau (on le suit à la trace)
        if (sub > 0.15f) {
            stamp(x - fx * 0.6f, z - fz * 0.6f, 0.9f + 0.5f * sub, 1.8f * sub * dt, 0f)
            fizzAcc += dt * 70f * sub
            while (fizzAcc >= 1f) {
                fizzAcc -= 1f
                val back = -0.8f + 2.6f * rf(); val side = (rf() - 0.5f) * 1.6f
                val ex = x - fx * back + rx * side; val ez = z - fz * back + rz * side
                emit(ex, wyAt(ex, ez) + 0.03f, ez, vx * 0.15f, 0.7f + 1.3f * rf(), vz * 0.15f, 0.22f + 0.2f * rf(), 0.04f + 0.05f * rf(), 0, 0f)
            }
        }
        // turbo : grande queue de coq derrière le moteur
        if (boost > 0.03f && sub < 0.2f) {
            tailAcc += dt * 800f * boost
            while (tailAcc >= 1f) {
                tailAcc -= 1f
                emit(stx + rx * (rf() - 0.5f) * 0.6f, 0.2f, stz + rz * (rf() - 0.5f) * 0.6f,
                    vx * 0.45f + rx * (rf() - 0.5f) * 3.4f, 5.5f + 6f * rf(), vz * 0.45f + rz * (rf() - 0.5f) * 3.4f,
                    0.7f + 0.5f * rf(), 0.03f + 0.06f * rf(), if (rnd.nextInt(3) == 0) boostLevel else 0, if (rnd.nextInt(5) == 0) 1f else 0f)
            }
        }
        if (boost > 0.03f && sub < 0.2f) {
            puffT += dt * 260f * boost
            while (puffT >= 1f) {
                puffT -= 1f
                emit(stx + rx * (rf() - 0.5f) * 0.7f, 0.25f, stz + rz * (rf() - 0.5f) * 0.7f,
                    vx * 0.5f + rx * (rf() - 0.5f) * 4.4f, 1.0f + 2.0f * rf(), vz * 0.5f + rz * (rf() - 0.5f) * 4.4f,
                    0.60f + 0.50f * rf(), 0.34f + 0.30f * rf(), if (rnd.nextInt(3) == 0) boostLevel else 0, 2f)
            }
        } else if (!air && sp > 0.5f) {
            // en croisière : un petit panache derrière l'hélice
            puffS += dt * 46f * sp
            while (puffS >= 1f) {
                puffS -= 1f
                emit(stx + rx * (rf() - 0.5f) * 0.4f, 0.15f, stz + rz * (rf() - 0.5f) * 0.4f,
                    vx * 0.6f + rx * (rf() - 0.5f) * 1.2f, 0.8f + 1.0f * rf(), vz * 0.6f + rz * (rf() - 0.5f) * 1.2f,
                    0.34f + 0.22f * rf(), 0.20f + 0.14f * rf(), 0, 2f)
            }
        }
        // anneau d'écume de la retombée
        if (ringT < 0.5f) {
            ringT += dt
            stamp(ringX, ringZ, 1.2f + ringT * 7.5f, 10f * (1f - ringT / 0.5f) * dt, 1f)
        }
        // vol des gouttes
        for (i in 0 until MAXP) {
            if (pLife[i] >= pTtl[i]) continue
            pLife[i] += dt
            val mist = pGlow[i] > 1.5f       // brume : légère, freinée par l'air
            pVy[i] -= (if (mist) 6.5f else 13f) * dt
            val d = 1f - dt * (if (mist) 1.7f else 0.6f)
            pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt; pZ[i] += pVz[i] * dt
            pVx[i] *= d; pVz[i] *= d
            if (pY[i] < -0.25f) pTtl[i] = 0f
        }
    }

    // ------------------------------------------------------------------ souffle des baleines (décor, au large)
    private val whaleP = FloatArray(5)
    private val spoutAcc = FloatArray(2)

    private fun whaleSpouts(dt: Float) {
        for (k in 0 until 2) {
            if (!BoatSeaLife.whaleBlowing(k, time)) { spoutAcc[k] = 0f; continue }
            BoatSeaLife.whalePose(k, time, whaleP)
            val hx = whaleP[0] + sin(whaleP[3]) * 3.4f; val hz = whaleP[2] + cos(whaleP[3]) * 3.4f
            val dx = hx - x; val dz = hz - z
            if (dx * dx + dz * dz > 400f * 400f) continue
            spoutAcc[k] += dt * 70f
            while (spoutAcc[k] >= 1f) {
                spoutAcc[k] -= 1f
                emit(hx + (rf() - 0.5f) * 0.5f, whaleP[1] + 1.75f, hz + (rf() - 0.5f) * 0.5f,
                    (rf() - 0.5f) * 1.4f, 4.5f + 3f * rf(), (rf() - 0.5f) * 1.4f,
                    1.0f + 0.6f * rf(), 0.6f + 0.45f * rf(), 0, 2f)
            }
        }
    }

    private fun wyAt(px: Float, pz: Float): Float = BoatWaves.height(px, pz, time)
}
