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
// glissade du côté appuyé sur la croix ; ensuite la croix dose l'arc en continu (voir BoatDrift) ; lâcher = turbo.
// Le haut-fond des rivages freine et ramène doucement ; le rivage lui-même (la ligne d'eau de BoatTrack) se longe sans
// casser la glissade ; seul un vrai choc de face l'arrête (le turbo gagné est donné). On n'est jamais bloqué.
//
// Tout tourne sur le fil OpenGL (step appelé une fois par image) ; l'écran ne fait qu'écrire [input] et
// lire quelques champs @Volatile pour l'affichage. Aucune allocation par image.
// ===========================================================================
internal class BoatWorld(
    /** La course en cours ; sans elle, on navigue seul (tests, réglages). */
    val race: BoatRace? = null
) {
    companion object {
        const val MAXP = 2000
        /** Genre d'une goutte qui est un papier de fête (voir pGlow et PART_FS). */
        const val PAPER = 0.25f
        /** Braise qui flotte dans l'air (lumineuse) et vapeur de la lave qui touche l'eau (brume qui monte). */
        const val EMBER = 1.25f
        const val STEAM = 3f
        /** Flamme et fumée noire derrière les pierres du volcan. */
        /** Paquet de lave lancé en l'air : une flamme qui retombe. */
        const val BLOB = 1.45f
        const val FIRE = 1.4f
        const val SMOKE = 3.5f
        const val MAXS = 420
        const val MAXW = 120
        /** Couleurs des paliers de turbo (0 = pas encore chargé) : blanc, vert citron, or, rose vif. */
        val LEVEL_COL = floatArrayOf(1f, 1f, 1f, 0.55f, 1f, 0.35f, 1f, 0.84f, 0.18f, 1f, 0.36f, 0.80f)
        /** Au-delà de cet angle d'arrivée (rad, ~32°), toucher un rivage est un vrai choc ; en dessous, on le longe. */
        private const val HIT_ANGLE = 0.56f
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
    /** Demande de remise au départ (posée par l'écran, appliquée par le fil de rendu). */
    @Volatile var resetRequested = false
    /** Le gros bouton du bonus vient d'être touché. */
    @Volatile var useRequested = false
    /** Course finie : le bateau continue tout seul, en douceur. */
    val coasting: Boolean get() = race != null && race.result > 0
    /** Secondes avant le départ (0 : parti) et palier du départ canon obtenu. */
    @Volatile var startLeft = 0f; private set
    @Volatile var startLevel = 0; private set
    /** Incrémenté chaque fois qu'on se sert d'un bonus. */
    @Volatile var usedItem = 0; private set
    private var heldBefore = false; private var lampsLit = 0; private var itemAuto = 0f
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
    /** Vrai tant que l'enfant n'a pas choisi son allure : les bateaux attendent sur la grille, feux éteints. */
    @Volatile var waiting = false
    /** Éclair de passage de palier (1 → 0). */
    var flash = 0f; private set
    var flashLevel = 0; private set
    val airborne: Boolean get() = hopU >= 0f
    /** Hélice (angle) et temps d'ombre : animations du modèle. */
    var prop = 0f; private set
    /** Manette : bouton Glisser déjà « consommé » par un saut (il faut le relâcher pour en refaire un). */
    private var driftArmed = false
    /** Manette : dosage de l'arc de la glissade par la croix, -1 (extérieur, très large) … +1 (intérieur, serré). */
    var driftSteer = 0f; private set
    /** Contact glissant avec un rivage, 0..1 (gerbe le long de la berge). */
    private var graze = 0f; private var grazeSide = 0f
    /** Manette : consigne de virage avant la courbe de réponse (rampe linéaire). */
    private var steerRaw = 0f
    /** Pilote auto : côté de la croix et bouton Glisser qu'il tient (affichage seulement). */
    @Volatile var autoShowSide = 0
    @Volatile var autoShowDrift = false
    /** Petit coup de grand-angle au déclenchement d'un turbo (degrés, s'éteint vite). */
    private var fovKick = 0f

    // --- tours ------------------------------------------------------------------
    @Volatile var lap = 0; private set
    @Volatile var lapTime = 0f; private set
    @Volatile var bestLap = 0f
    @Volatile var lastLap = 0f; private set
    /** Incrémenté à chaque tour bouclé (l'écran s'en sert pour son petit bandeau). */
    @Volatile var lapToken = 0; private set
    @Volatile var lastWasBest = false; private set
    private var cp1 = false; private var cp2 = false; private var prevProg = 0f
    private var statBumps = 0; private var statSand = 0f; private var statBoosts = 0; private var statDrifts = 0; private var statGraze = 0f; private var statLongest = 0f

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

    // --- les pierres du volcan (seulement sur son île)
    val bombs: BoatBombs? = if (BoatTrack.course.look.lava) BoatBombs() else null
    /** Incrémenté à chaque pierre reçue (l'écran fait vibrer). */
    @Volatile var shaken = 0; private set
    /** Lueur de la lave sur le bateau, 0..1 (lissée). */
    var glow = 0f; private set

    // --- le podium après l'arrivée
    val podium = BoatPodium()
    /** Demande de podium (posée par l'écran après l'arrivée, appliquée par le fil de rendu). */
    @Volatile var podiumRequested = false
    /** Largeur sur hauteur de l'image (écrit par le rendu) : la caméra du podium s'y adapte. */
    @Volatile var aspect = 1.8f
    private var slipAcc = 0f

    init { BoatTrack.ensure(); BoatPickups.ensure(); reset() }

    private fun startTime() = if (race != null) BoatRace.START_T else 1.4f

    /** Remet toutes les étoiles sur l'eau (départ et chaque nouveau tour). */
    private fun respawnStars() {
        for (i in 0 until BoatPickups.STAR_MAX) { starOn[i] = i < pk.starN; starPopT[i] = -9f }
        stars = 0
    }

    fun reset() {
        podium.stop(); podiumRequested = false; bombs?.clear(); quake = 0.6f; fountain = 0f; burstGlow = 0f
        respawnStars(); lastStars = 0
        driftArmed = false; driftSteer = 0f; graze = 0f; autoPick = 0
        steerRaw = 0f; fovKick = 0f
        for (i in 0 until BoatPickups.BUB_MAX) { bubWait[i] = 0f; bubPopT[i] = -9f }
        idx = 0
        x = BoatTrack.px[0]; z = BoatTrack.pz[0]
        sHead = BoatTrack.heading(0); vHead = sHead; slew = 0f; slewV = 0f; yaw = sHead
        speed = 0f; hopU = -1f; hopY = 0f; driftDir = 0; driftT = 0f; level = 0; charge = 0f; steerIn = 0f; autoDrift = false
        boostLeft = 0f; boost = 0f; startT = startTime(); lap = 0; lapTime = 0f; lastLap = 0f
        cp1 = false; cp2 = false; prevProg = 0f; camInit = false
        for (i in 0 until MAXP) pTtl[i] = 0f
        for (i in 0 until MAXW) wAge[i] = 99f
        startLevel = 0; heldBefore = false; lampsLit = 0; usedItem = 0; useRequested = false; itemAuto = 0f; startLeft = startT
        if (race != null) {
            race.reset()
            x = race.me.x; z = race.me.z; idx = race.me.idx; sHead = race.me.vHead; vHead = sHead; yaw = sHead; prevProg = idx.toFloat() / BoatTrack.n
        }
    }

    private fun rf(): Float = rnd.nextFloat()

    private fun smooth(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // ------------------------------------------------------------------ le podium

    private fun stepPodium(race: BoatRace, dt: Float) {
        val p = podium; val before = p.t; p.step(dt, time, aspect)
        for (k in 0 until 4) {
            val b = race.all[p.order[k]]
            if (b === race.me) { x = p.x[k]; y = p.y[k]; z = p.z[k]; yaw = p.yaw[k]; pitch = p.pitch[k]; roll = p.roll[k]; b.x = x; b.z = z }
            else (b as BoatRival).let { it.x = p.x[k]; it.y = p.y[k]; it.z = p.z[k]; it.yaw = p.yaw[k]; it.pitch = p.pitch[k]; it.roll = p.roll[k] }
            if (p.gliding[k]) stamp(p.x[k] - sin(p.yaw[k]) * 1.7f, p.z[k] - cos(p.yaw[k]) * 1.7f, 0.85f, 7f * dt, 0f)
        }
        // les bonds (gerbe au départ, choc à l'arrivée) ; la fête commence quand le vainqueur est en place
        vHead = p.face; speed = 0f
        for (k in 0 until 3) {
            val up = p.landing(k) - 0.60f
            if (before < up && p.t >= up) { burst(p.x[k], 0.2f, p.z[k], 90, 3.6f, 4.6f, 0); stamp(p.x[k], p.z[k], 1.9f, 1f, 1f); BoatSound.hop() }
            if (before < p.landing(k) && p.t >= p.landing(k)) { burst(p.x[k], p.y[k] - 0.1f, p.z[k], 24, 2.6f, 1.4f, 0); BoatSound.land(); BoatSound.star(5 - 2 * k) }
        }
        if (before < BoatPodium.CHEER && p.t >= BoatPodium.CHEER) {
            BoatSound.lap(true)
            for (e in -1..1 step 2) for (i in 0 until 110) {
                val lx = p.plan.poles[6] * e; val lz = 1.4f
                slip(lx, 1.6f, lz, -e * (1.4f + 4.2f * rf()), 6.5f + 4.5f * rf(), (rf() - 0.35f) * 3.2f)
            }
            // et, pour l'enfant, sa propre pluie de papiers, où qu'il soit
            for (i in 0 until 70) slip(p.lx(x, z) + (rf() - 0.5f) * 5f, y + 3.6f + 1.8f * rf(), p.lz(x, z) - 0.6f + (rf() - 0.7f) * 2.4f, (rf() - 0.5f) * 1.2f, 0.6f * rf(), (rf() - 0.5f) * 1.2f)
        }
        if (p.t > BoatPodium.CHEER) {
            slipAcc += dt * (if (p.t < BoatPodium.DUR) 34f else 12f)
            while (slipAcc >= 1f) { slipAcc -= 1f; val lx = (rf() - 0.5f) * 14f; val lz = -2.5f + 9f * rf(); slip(lx, 7.6f + 1.5f * rf(), lz, (rf() - 0.5f) * 0.8f, -0.4f, (rf() - 0.5f) * 0.8f) }
            // le quatrième retombe dans l'eau à chaque bond : de l'écume autour de lui
            if (p.child == 3) { stamp(x, z, 1.7f, 1.6f * dt, 1f) }
        }
        fly(dt)
        camX = p.cam[0]; camY = p.cam[1]; camZ = p.cam[2]; tgtX = p.cam[3]; tgtY = p.cam[4]; tgtZ = p.cam[5]; camRoll = 0f; camFov = p.fov
        BoatSound.update(0.10f, 0f, 0f)
    }

    // ------------------------------------------------------------------ l'île du volcan
    private var steamAcc = 0f; private var emberAcc = 0f; private val rock = FloatArray(3); private val was = FloatArray(3 * BoatBombs.MAX); private val trail = FloatArray(BoatBombs.MAX)
    private var quake = 0.6f; private var fountain = 0f; private var fireAcc = 0f; private var fallAcc = 0f
    /** Le volcan gronde : 1 au moment de l'éruption, puis s'éteint (éclaire la fumée). */
    var burstGlow = 0f; private set

    /** De temps en temps, une vraie éruption : une gerbe de feu au-dessus du cratère, une bouffée noire, et des pierres. */
    private fun eruption(v: BoatBombs, dt: Float) {
        if (startT <= 0f) quake -= dt; burstGlow = max(0f, burstGlow - dt * 0.42f)
        if (quake <= 0f) { quake = 9f + 6f * rf(); fountain = 1.5f; burstGlow = 1f; v.hurry(); BoatSound.rumble() }
        if (fountain <= 0f) return
        fountain -= dt; fireAcc += dt * 170f
        while (fireAcc >= 1f) {
            fireAcc -= 1f; val a = rf() * TWO_PI; val s = 5f + 13f * rf(); val y0 = BoatLava.VH * 0.84f
            emit(BoatLava.VX + cos(a) * 3f, y0, BoatLava.VZ + sin(a) * 3f, cos(a) * s, 11f + 15f * rf(), sin(a) * s, 2.0f + 1.0f * rf(), 1.7f + 1.9f * rf(), 0, BLOB, 1f, 0.30f + 0.2f * rf(), 0.05f)
            if (rnd.nextInt(5) == 0) emit(BoatLava.VX + cos(a) * 4f, y0 + 3f, BoatLava.VZ + sin(a) * 4f, cos(a) * 4f - 3f, 9f + 5f * rf(), sin(a) * 4f, 2.6f + rf(), 6f + 3f * rf(), 0, SMOKE, 0.30f, 0.22f, 0.23f)
        }
    }

    private fun volcano(v: BoatBombs, dt: Float) {
        glow += (BoatLava.glowAt(x, z) - glow) * min(1f, dt * 5f)
        val running = race != null && startT <= 0f && !coasting
        v.step(dt, idx * BoatTrack.STEP, speed, race?.time ?: 0f, running) { k ->
            val hx = v.x[k]; val hz = v.z[k]
            splash(hx, hz)
            // un seul effet pour tous : une secousse, un peu d'élan perdu ; la grande bouée protège
            if (race != null && v.near(k, x, z) && race.me.shield <= 0f && race.me.calm <= 0f) {
                if (hopU < 0f && driftDir == 0) hop(); speed *= 0.72f; race.me.calm = 1.5f; shaken++; BoatSound.bump()
            }
            race?.rivals?.let { rs -> for (r in rs) if (v.near(k, r.x, r.z) && r.shield <= 0f) { r.slow = max(r.slow, 0.9f) } }
        }
        // la traînée : étincelles et fumée derrière chaque pierre
        for (k in 0 until BoatBombs.MAX) if (v.t[k] >= 0f) {
            v.pose(k, rock); val o = k * 3
            if (v.t[k] <= dt * 1.5f) { was[o] = rock[0]; was[o + 1] = rock[1]; was[o + 2] = rock[2]; trail[k] = 0f }
            val dx = rock[0] - was[o]; val dy = rock[1] - was[o + 1]; val dz = rock[2] - was[o + 2]; val d = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            // semée au mètre, pas à l'image : la même traînée à toutes les cadences
            var at = trail[k]
            while (at < d) {
                val u = at / d; val px = was[o] + dx * u; val py = was[o + 1] + dy * u; val pz = was[o + 2] + dz * u; val j = BoatBombs.SIZE * 0.7f
                emit(px + (rf() - 0.5f) * j, py + (rf() - 0.5f) * j, pz + (rf() - 0.5f) * j, dx / dt * 0.10f, 1.2f, dz / dt * 0.10f, 0.35f + 0.35f * rf(), 1.0f + 0.5f * rf(), 0, FIRE, 1f, 0.36f + 0.16f * rf(), 0.06f)
                emit(px + (rf() - 0.5f) * j, py + 0.5f, pz + (rf() - 0.5f) * j, 0f, 0.8f, 0f, 1.2f + 0.7f * rf(), 2.0f + 0.9f * rf(), 0, SMOKE, 0.25f, 0.19f, 0.20f)
                at += 1.1f
            }
            trail[k] = at - d; was[o] = rock[0]; was[o + 1] = rock[1]; was[o + 2] = rock[2]
        }
        eruption(v, dt)
        lavaAir(dt)
    }

    /** Impact : gerbe, anneau d'écume, bouffée de vapeur, quelques braises. */
    private fun splash(hx: Float, hz: Float) {
        val v = vHead; val s = speed; vHead = 0f; speed = 0f
        burst(hx, 0.2f, hz, 90, 4.8f, 7f, 0); vHead = v; speed = s
        // la colonne d'eau, haute et étroite, puis la vapeur
        for (i in 0 until 90) { val u = rf(); emit(hx + (rf() - 0.5f) * 1.6f, 0.2f, hz + (rf() - 0.5f) * 1.6f, (rf() - 0.5f) * 2.6f, 7f + 10f * u, (rf() - 0.5f) * 2.6f, 1.0f + 0.7f * u, 0.09f + 0.16f * rf(), 0, 0f, 0.95f, 0.97f, 1f) }
        for (i in 0 until 22) { val u = i / 21f; emit(hx + (rf() - 0.5f) * 1.5f, 0.5f + 1.0f * u, hz + (rf() - 0.5f) * 1.5f, (rf() - 0.5f) * 1.4f, 1.5f + 8.5f * u, (rf() - 0.5f) * 1.4f, 0.9f + 0.8f * rf(), 1.1f + 0.7f * rf(), 0, STEAM, 0.97f, 0.95f, 0.95f) }
        stamp(hx, hz, 2.9f, 1f, 1f); stamp(hx, hz, 1.6f, 1f, 0f); ringT = 0f; ringX = hx; ringZ = hz
        for (i in 0 until 16) emit(hx + (rf() - 0.5f) * 2.4f, 0.4f + rf(), hz + (rf() - 0.5f) * 2.4f, (rf() - 0.5f) * 2f, 1.4f + 2f * rf(), (rf() - 0.5f) * 2f, 1.1f + 0.8f * rf(), 0.9f + 0.7f * rf(), 0, STEAM, 0.93f, 0.89f, 0.88f)
        for (i in 0 until 10) emit(hx, 0.5f, hz, (rf() - 0.5f) * 6f, 3f + 4f * rf(), (rf() - 0.5f) * 6f, 0.7f + 0.5f * rf(), 0.09f + 0.06f * rf(), 0, EMBER, 1f, 0.50f, 0.14f)
        val dx = hx - x; val dz = hz - z; if (dx * dx + dz * dz < 60f * 60f) BoatSound.land()
    }

    /** L'air de l'île : la vapeur au bord des coulées, et des braises qui dérivent. */
    private fun lavaAir(dt: Float) {
        fallAcc += dt * 60f
        while (fallAcc >= 1f) {
            fallAcc -= 1f; val f = BoatLava.FALLS; val k = rnd.nextInt(f.size / 4) * 4; val i = BoatTrack.at(f[k + 1] + (rf() * 2f - 1f) * (f[k + 2] + 0.5f))
            val lat = (if (f[k] < 0.5f) -1f else 1f) * (BoatTrack.edge[f[k].toInt()][i] - 0.2f - 0.8f * rf()); val px = BoatTrack.px[i] - BoatTrack.tz[i] * lat; val pz = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
            val dx = px - x; val dz = pz - z; if (dx * dx + dz * dz > 120f * 120f) continue
            emit(px, 0.3f, pz, -0.7f - 0.5f * rf(), 2.0f + 2.4f * rf(), (rf() - 0.5f) * 1.2f, 2.0f + 1.2f * rf(), 2.0f + 1.4f * rf(), 0, STEAM, 0.97f, 0.86f, 0.82f)
        }
        steamAcc += dt * 95f
        while (steamAcc >= 1f) {
            steamAcc -= 1f
            // un point au hasard sur les rives proches ; il ne fume que si la lave y touche l'eau
            val i = BoatTrack.at(idx * BoatTrack.STEP - 14f + 95f * rf()); val sd = rnd.nextInt(2)
            if (BoatTrack.kind[sd][i] != BoatTrack.LAVA) continue
            val lat = (if (sd == 0) -1f else 1f) * (BoatTrack.edge[sd][i] - 0.1f + 0.5f * rf())
            emit(BoatTrack.px[i] - BoatTrack.tz[i] * lat, 0.35f + 0.4f * rf(), BoatTrack.pz[i] + BoatTrack.tx[i] * lat, -0.5f - 0.4f * rf(), 1.1f + 1.1f * rf(), (rf() - 0.5f) * 0.6f,
                2.2f + 1.6f * rf(), 1.3f + 1.2f * rf(), 0, STEAM, 0.93f, 0.84f, 0.81f)
        }
        emberAcc += dt * 16f
        while (emberAcc >= 1f) {
            emberAcc -= 1f; val a = camHead + (rf() - 0.5f) * 2.0f; val d = 7f + 30f * rf()
            emit(camX + sin(a) * d, 0.6f + 7f * rf(), camZ + cos(a) * d, -0.7f + 0.9f * (rf() - 0.5f), 0.5f + 0.9f * rf(), 0.9f * (rf() - 0.5f), 1.8f + 1.6f * rf(), 0.045f + 0.045f * rf(), 0, EMBER, 1f, 0.46f, 0.12f)
        }
    }

    private fun emit(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, ttl: Float, size: Float, lv: Int, kind: Float, r: Float, g: Float, b: Float) {
        emit(x, y, z, vx, vy, vz, ttl, size, lv, kind); val i = (pNext + MAXP - 1) % MAXP; pR[i] = r; pG[i] = g; pB[i] = b
    }

    /** Un papier de fête : lancé dans le repère du quai, il plane en tournant. */
    private fun slip(lx: Float, py: Float, lz: Float, vx: Float, vy: Float, vz: Float) {
        val p = podium; val c = cos(p.face); val s = sin(p.face); val px = p.wx(lx, lz); val pz = p.wz(lx, lz)
        emit(px, py, pz, vx * c + vz * s, vy, -vx * s + vz * c, 2.6f + 1.6f * rf(), 0.085f + 0.05f * rf(), 0, PAPER)
        val i = (pNext + MAXP - 1) % MAXP; val k = rnd.nextInt(5) * 3
        pR[i] = BoatPodium.PAPER[k]; pG[i] = BoatPodium.PAPER[k + 1]; pB[i] = BoatPodium.PAPER[k + 2]
    }

    // ------------------------------------------------------------------ pas de simulation
    fun step(dtIn: Float) {
        val dt = if (dtIn > 0.05f) 0.05f else dtIn
        stampN = 0
        if (resetRequested) { resetRequested = false; reset() }
        if (paused || dt <= 0f) return
        time += dt
        if (race != null) {
            if (podiumRequested) {
                podiumRequested = false
                if (race.result > 0 && !podium.on) {
                    podium.start(race.result, BoatPodium.ranked(race)); boost = 0f; flash = 0f; slipAcc = 0f
                    for (i in 0 until MAXP) pTtl[i] = 0f
                }
            }
            if (podium.on) { bombs?.let { it.clear(); lavaAir(dt) }; stepPodium(race, dt); return }
        }
        val n = BoatTrack.n
        val cruise = tu.cruise
        idx = BoatTrack.nearest(x, z, idx)
        val th = BoatTrack.heading(idx)

        val driftOnly = tu.driftOnly
        // manette : le bouton Glisser seul décide de la glissade, la croix de son côté puis de son arc (le pilote auto s'en sert aussi)
        val pad = tu.scheme == BoatTuning.PAD
        val auto = tu.autopilot || coasting
        var want = if (!auto) input else if (pad) autopilotPad(dt) else autopilot(driftOnly)
        // glisse seule : tout appui est une glissade ; sinon le double tape tenu, ou le bouton Glisser de la manette
        val wantDrift = driftOnly || (if (auto) autoDrift else inputDrift)
        // (pilote auto : ce qu'il « appuie », pour que la manette à l'écran le montre)
        if (tu.autopilot) { autoShowSide = want; autoShowDrift = autoDrift } else if (autoShowSide != 0 || autoShowDrift) { autoShowSide = 0; autoShowDrift = false }
        if (startT > 0f) {
            if (race != null && !waiting) startTrick(if (pad) inputDrift else input != 0)
            if (!waiting) startT -= dt; want = 0
            if (startT <= 0f) {
                BoatSound.go(); if (race != null) { race.go(); driftArmed = true }
                if (startLevel > 0) { turbo(startLevel); burst(x, 0.3f, z, 60, 4f, 4f, startLevel) }
            }
            startLeft = max(0f, startT)
        }
        regrip -= dt; bumpCd -= dt

        // --- dérapage : relâcher déclenche le turbo, appuyer lance le petit saut
        if (pad) {
            if (driftDir != 0 && !wantDrift) release(true)
            if (wantDrift && driftDir == 0 && regrip <= 0f && startT <= 0f) {
                // côté déjà choisi : saut + glissade tout de suite ; sinon petit saut d'attente, la glissade part dès que
                // la croix donne un côté (sans relâcher le bouton)
                if (want != 0) { startDrift(want, hopU < 0f); driftArmed = true }
                else if (!driftArmed) { driftArmed = true; if (hopU < 0f) hop() }
            }
            if (!wantDrift) driftArmed = false
        } else {
            if (driftDir != 0 && (want != driftDir || !wantDrift)) release(true)
            if (driftDir == 0 && want != 0 && wantDrift && hopU < 0f && regrip <= 0f) startDrift(want, true)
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
        // manette, en glissade : la croix dose l'arc (elle répond dès l'image suivante, saut compris)
        driftSteer = if (pad && driftDir != 0) BoatDrift.ramp(driftSteer, (want * driftDir).toFloat(), dt) else 0f

        if (hopU >= 0f) {
            hopU += dt / max(tu.hopT, 0.05f)
            if (hopU >= 1f) { hopU = -1f; hopY = 0f; land() } else hopY = tu.hopH * 4f * hopU * (1f - hopU)
        }
        val air = hopU >= 0f

        // --- barre
        var omega = 0f
        if (driftDir != 0) {
            val r0 = tu.radius
            val kv = if (pad) BoatDrift.curvature(driftSteer, r0, tu.driftIn, tu.driftOut) else 1f / max(r0 / (1f + tu.tighten * driftT), r0 * 0.42f)
            omega = -driftDir * max(speed, cruise * 0.6f) * kv * (if (air) 0.4f else 1f)
            if (pad) {
                // déjà très en travers du chenal : la rotation se fond dans celle du chenal (la glissade continue)
                val g = BoatDrift.guard(-driftDir * wrap(sHead - th))
                if (g > 0f) omega += (BoatTrack.curvature(idx) * speed - omega) * g
            }
            if (!air) {
                driftT += dt
                val c = min(charge + dt * (if (pad) BoatDrift.chargeRate(driftSteer, tu.levelT) else 1f / max(tu.levelT, 0.1f)), 3f)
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
        // les dauphins tirent le bateau dans le chenal ; la croix garde son mot à dire
        val tow = race != null && race.me.tow > 0f
        if (tow && driftDir == 0) {
            val la = (idx + ((9f + speed * 0.5f) / BoatTrack.STEP).toInt()) % n
            omega = omega * 0.6f + (wrap(atan2(BoatTrack.px[la] - x, BoatTrack.pz[la] - z) - vHead) * 2.6f).coerceIn(-1.3f, 1.3f)
        }
        // jamais à contresens : au-delà de ~105° d'écart au chenal, le bateau revient de lui-même
        val off = wrap(sHead - th)
        if (abs(off) > 1.85f) {
            if (driftDir != 0 && !pad) { release(false); android.util.Log.i("BoatGl", "drift cut: wrong way") }
            omega = if (off > 0f) -2.6f else 2.6f
        }
        sHead += omega * dt
        // virage normal : la coque accroche (presque aucune glisse) ; en glissade ou en « glisse seule » : réglage
        // (fondu en ~0,3 s à la sortie d'une glissade, pour que la trajectoire ne fasse pas de cassure)
        // (manette : retard plafonné, sinon la trajectoire ne répondrait à la croix qu'une demi-seconde plus tard)
        val tauT = if (!driftOnly && driftDir == 0) 0.04f + 0.08f * tu.slide else (0.04f + 0.5f * tu.slide).coerceAtMost(if (pad) 0.24f else 9f)
        tauCur = if (driftOnly || tauT > tauCur) tauT else tauCur + (tauT - tauCur) * min(1f, dt * 3.5f)
        val tau = tauCur
        vHead += wrap(sHead - vHead) * (1f - exp(-dt / tau))

        // --- vitesse : croisière, sable, turbo
        val lat0 = BoatTrack.lateral(x, z, idx)
        val sd0 = if (lat0 < 0f) 0 else 1
        // haut-fond : les derniers mètres d'eau claire avant la berge ; en glissade il freine deux fois moins
        val sand = smooth(-min(BoatTrack.shelf[sd0][idx], 3.5f) - 1f, -BoatTrack.HULL, abs(lat0) - BoatTrack.edge[sd0][idx]) * (if (pad && driftDir != 0) 0.5f else 1f)
        if (boostLeft > 0f) {
            boostLeft -= dt
            boost = if (boostLeft > 0f) boostAmp * min(1f, boostLeft / boostDur * 2.4f) else 0f
        } else boost = 0f
        // (virage normal serré : légère perte de vitesse, jusqu'à 6 %)
        val held = if (race == null) 1f else if (coasting) 0.62f else (if (race.me.wobble > 0f) 0.80f else 1f) * (if (race.me.slow > 0f) 0.84f else 1f)
        val target = if (startT > 0f) 0f else held * cruise * (1f - 0.42f * sand) * (1f + boost * tu.boostK) * (1f - 0.06f * abs(steerIn))
        val k = if (target > speed) (if (boost > 0f) 6f else 1.5f) else 2.5f
        speed += (target - speed) * min(1f, dt * k)

        x += sin(vHead) * speed * dt
        z += cos(vHead) * speed * dt

        if (race != null) raceStep(race, dt)

        // --- rivage : on le longe, on ne le franchit pas
        idx = BoatTrack.nearest(x, z, idx)
        shore(dt, pad)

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
            val ctl = when (tu.scheme) { BoatTuning.PAD -> "gamepad"; BoatTuning.DRIFT_ONLY -> "drift-only"; else -> "steer+double-tap" }
            android.util.Log.i("BoatGl", "lap ${lap + 1}: ${lastLap} s, starfish $stars/${pk.starN}, boosts $statBoosts, shore bumps $statBumps, graze ${statGraze} s, shallows ${statSand} s, longest drift ${statLongest} s, preset ${tu.preset}, autopilot ${tu.autopilot}, controls $ctl, drifts $statDrifts")
            statBumps = 0; statSand = 0f; statBoosts = 0; statDrifts = 0; statGraze = 0f; statLongest = 0f
            respawnStars()
            lap++; lapTime = 0f; cp1 = false; cp2 = false; lapToken++
            BoatSound.lap(lastWasBest)
        }
        prevProg = prog

        pickups(dt)
        whaleSpouts(dt)

        // --- pose : travers, tangage, roulis, portée par la houle
        // (virage normal : le nez rentre à peine dans le virage, ~4°)
        // (manette : la croix se lit sur la coque, plus en travers quand on resserre ; le nez rentre un peu plus franchement en virage normal)
        val slewT = -driftDir * (tu.slewDeg * PI.toFloat() / 180f) * (if (pad) BoatDrift.slewK(driftSteer) else 1f + 0.25f * min(1f, driftT * tu.tighten)) -
            steerIn * (if (pad) 0.10f else 0.07f)
        slewV += ((slewT - slew) * 120f - slewV * 14f) * dt
        slew += slewV * dt
        yaw = sHead + slew
        // (savonné : la coque zigzague, la trajectoire et la barre restent à l'enfant)
        if (race != null && race.me.wobble > 0f) yaw += 0.42f * sin(race.me.wobble * 22f) * min(1f, race.me.wobble * 3f)
        val fx = sin(yaw); val fz = cos(yaw); val rx = -fz; val rz = fx
        val wy = BoatWaves.height(x, z, time)
        val gx = BoatWaves.slopeX(x, z, time); val gz = BoatWaves.slopeZ(x, z, time)
        val sp = speed / cruise
        var pT = atan(gx * fx + gz * fz) * 0.85f + 0.03f + 0.06f * sp + boost * 0.22f
        if (air) pT += 0.20f * cos(hopU * PI.toFloat())
        // gîte : forte en glissade, plus douce en virage normal (un peu plus marquée à la manette : on sent le virage)
        val rT = -atan(gx * rx + gz * rz) * 0.85f + driftDir * (0.26f + 0.08f * driftSteer) * (if (air) 0.5f else 1f) + steerIn * (if (pad) 0.21f else 0.15f) * min(1f, sp)
        val kk = min(1f, dt * 8f)
        pitch += (pT - pitch) * kk; roll += (rT - roll) * kk
        y = wy * 0.9f + 0.06f * sp + hopY
        prop += dt * (20f + 60f * sp)
        flash = max(0f, flash - dt * 2.2f)

        effects(dt, fx, fz, rx, rz, sp, air)
        if (race != null) raceEffects(race, dt, fx, fz)
        bombs?.let { volcano(it, dt) }
        camera(dt, pad)
        BoatSound.update(sp, if (driftDir != 0 && !air) 1f else 0.3f * abs(steerIn), boost)
    }

    // ------------------------------------------------------------------ course
    private fun turbo(lv: Int, amp: Float = when (lv) { 1 -> 0.55f; 2 -> 0.8f; else -> 1f }, dur: Float = tu.boostT * (0.5f + 0.5f * amp)) {
        boostAmp = amp; boostDur = dur; boostLeft = dur; boostLevel = lv; boost = amp; flash = 1f; flashLevel = lv; fovKick = 4f + 2.5f * lv
        BoatSound.boost(lv); statBoosts++
    }

    /** Les feux : un son par feu, et l'appui au bon moment (le dernier compte). */
    private fun startTrick(held: Boolean) {
        val lit = BoatRace.lamps(startT)
        if (lit != lampsLit) { lampsLit = lit; if (lit > 0) BoatSound.lamp(lit) }
        if (held && !heldBefore) startLevel = BoatRace.startBoost(startT)
        heldBefore = held
    }

    private fun raceStep(race: BoatRace, dt: Float) {
        val me = race.me
        me.x = x; me.z = z; me.vHead = vHead; me.speed = speed
        race.step(dt, time, startT <= 0f)
        if (startT > 0f) return
        x = me.x + me.kx * dt; z = me.z + me.kz * dt
        // se servir du bonus
        if (tu.autopilot && me.item != BoatItems.NONE && me.itemWait <= 0f) { itemAuto += dt; if (itemAuto > 1.5f) { itemAuto = 0f; useRequested = true } }
        if (useRequested) {
            useRequested = false
            val used = race.use(me)
            if (used != BoatItems.NONE) {
                usedItem++
                when (used) {
                    BoatItems.FAN -> turbo(3, 1f, BoatItems.FAN_T)
                    BoatItems.DOLPHINS -> turbo(2, 1f, BoatItems.TOW_T)
                    BoatItems.SOAP -> { BoatSound.item(); burst(x - sin(vHead) * 2.4f, 0.3f, z - cos(vHead) * 2.4f, 40, 2.6f, 2.6f, 0) }
                    BoatItems.WAVE -> { BoatSound.land(); burst(x + sin(vHead) * 2.4f, 0.3f, z + cos(vHead) * 2.4f, 90, 5f, 4.5f, 0) }
                    else -> BoatSound.item()
                }
            }
        }
        val ev = race.events; race.events = 0
        if (ev == 0) return
        if (ev and EV_CRATE != 0) { BoatSound.crate(); burst(race.evX, 0.6f, race.evZ, 40, 4f, 4f, 2) }
        if (ev and EV_TOUCH != 0) { BoatSound.touch(); burst(race.evX, 0.3f, race.evZ, 24, 3.4f, 3f, 0) }
        if (ev and EV_SOAP != 0) { BoatSound.touch(); burst(x, 0.4f, z, 60, 3f, 3f, 0) }
        if (ev and EV_WAVE != 0) { if (hopU < 0f) hop(); burst(x, 0.4f, z, 90, 5f, 5f, 0) }
        if (ev and EV_SAVED != 0) { BoatSound.item(); burst(x, 0.8f, z, 60, 5f, 4f, 2) }
    }

    /** Écume et gerbes des autres bateaux et des bonus, seulement près de la caméra. */
    private val rBow = FloatArray(3)
    private fun raceEffects(race: BoatRace, dt: Float, fx0: Float, fz0: Float) {
        for (r in race.rivals) {
            val dx = r.x - x; val dz = r.z - z; val d2 = dx * dx + dz * dz
            if (d2 > 62f * 62f) continue
            val sp = r.speed / tu.cruise; if (sp < 0.08f || r.airborne) continue
            val fx = sin(r.yaw); val fz = cos(r.yaw); val rx = -fz; val rz = fx; val vx = sin(r.vHead) * r.speed; val vz = cos(r.vHead) * r.speed
            stamp(r.x - fx * 2f, r.z - fz * 2f, 0.62f + 0.22f * sp + 0.6f * r.boost, (13f * sp + 12f * r.boost) * dt, 0f)
            // le V du sillage, en quelques points qui se suivent
            for (s in -1..1 step 2) for (q in 1..4) { val b = q * 1.6f; stamp(r.x - fx * b + rx * s * (0.8f + b * 0.36f), r.z - fz * b + rz * s * (0.8f + b * 0.36f), 0.34f + 0.05f * q, 3f * sp * dt, 0f) }
            if (r.driftDir != 0) stamp(r.x - fx * 0.9f - r.driftDir * rx * 1.5f, r.z - fz * 0.9f - r.driftDir * rz * 1.5f, 1.1f, 4.2f * dt, 0f)
            if (d2 > 40f * 40f) continue
            val k = r.number
            rBow[k] += dt * ((if (r.driftDir != 0) 260f else 70f) * sp + 160f * r.boost)
            while (rBow[k] >= 1f) {
                rBow[k] -= 1f
                val drift = r.driftDir != 0 && rnd.nextInt(4) != 0
                val sd = if (drift) -r.driftDir.toFloat() else if (rnd.nextBoolean()) 1f else -1f; val at = if (drift) -1.4f * rf() else 1.2f; val o = if (drift) 3f + 4f * rf() else 2.2f + 2.4f * rf()
                emit(r.x + fx * at + rx * sd * 0.6f, 0.15f + r.y, r.z + fz * at + rz * sd * 0.6f, vx * 0.45f + rx * sd * o, 1.6f + 3f * rf(), vz * 0.45f + rz * sd * o,
                    0.4f + 0.35f * rf(), 0.025f + 0.045f * rf(), if (drift) min(3, r.charge.toInt()) else 0, 0f)
            }
        }
        for (k in 0 until BoatItems.SOAP_MAX) if (race.soapT[k] > 0f) stamp(race.soapX[k], race.soapZ[k], 2.0f, 5f * dt, 0f)
        for (k in 0 until BoatItems.WAVE_MAX) if (race.waveT[k] > 0f) {
            val i = BoatTrack.at(race.waveM[k])
            for (q in -3..3) {
                val lat = race.waveLat[k] + q * 1.7f; val px = BoatTrack.px[i] - BoatTrack.tz[i] * lat; val pz = BoatTrack.pz[i] + BoatTrack.tx[i] * lat
                stamp(px, pz, 1.2f, 12f * dt, 0f)
                val dx = px - x; val dz = pz - z
                if (dx * dx + dz * dz < 60f * 60f && rnd.nextInt(2) == 0) emit(px, 1.1f, pz, BoatTrack.tx[i] * 26f + (rf() - 0.5f) * 2f, 1.5f + 2f * rf(), BoatTrack.tz[i] * 26f + (rf() - 0.5f) * 2f, 0.4f + 0.3f * rf(), 0.16f + 0.2f * rf(), 0, 2f)
            }
        }
        // les dauphins fendent l'eau devant
        if (race.me.tow > 0f) for (s in -1..1 step 2) stamp(x + fx0 * 5.6f - fz0 * s * 1.3f, z + fz0 * 5.6f + fx0 * s * 1.3f, 0.7f, 6f * dt, 0f)
    }

    // ------------------------------------------------------------------ rivages
    /**
     * Contact avec les bords, à la ligne d'eau dessinée. Sur le haut-fond, un cap qui sort est doucement redressé. Au
     * rivage : de biais, le bateau file le long de la berge (la glissade et sa charge continuent) ; de face, vrai choc :
     * il rebondit vers le chenal, la glissade s'arrête mais donne le turbo déjà gagné.
     */
    private fun shore(dt: Float, pad: Boolean) {
        val lat = BoatTrack.lateral(x, z, idx)
        val sd = if (lat < 0f) 0 else 1; val sg = if (lat < 0f) -1f else 1f
        val e = abs(lat) - BoatTrack.edge[sd][idx] + BoatTrack.HULL
        graze = max(0f, graze - dt * 4f)
        val th = BoatTrack.heading(idx)
        // angle vers l'extérieur de la trajectoire et de la barre (le cap diminue vers la droite)
        val outV = -sg * wrap(vHead - th); val outS = -sg * wrap(sHead - th)
        if (e <= 0f) {
            val near = smooth(-min(BoatTrack.shelf[sd][idx], 3.5f), 0f, e)
            if (near > 0f && outV > 0f) {
                val k = 1f - exp(-dt * 1.6f * near)
                vHead += sg * outV * k
                if (outS > 0f) sHead += sg * outS * k
            }
            return
        }
        x += BoatTrack.tz[idx] * sg * e
        z -= BoatTrack.tx[idx] * sg * e
        if (outV > HIT_ANGLE && bumpCd <= 0f) {
            val des = th + sg * 0.30f      // vers l'intérieur du chenal
            sHead += wrap(des - sHead) * 0.55f
            vHead += wrap(des - vHead) * 0.70f
            bumpCd = 0.5f; speed *= 0.8f; statBumps++
            android.util.Log.i("BoatGl", "shore bump (${(outV * 57.3f).toInt()} deg)")
            if (driftDir != 0) { release(pad); regrip = 0.30f }
            burst(x, 0.3f, z, 30, 4.5f, 4f, 0)
            stamp(x, z, 2.2f, 0.9f, 0f)
            BoatSound.bump()
        } else {
            // on longe : trajectoire ramenée à la tangente (un peu vers l'intérieur), légère perte de vitesse
            val k = 1f - exp(-dt * 16f)
            if (outV > -0.05f) vHead += sg * (outV + 0.05f) * k
            if (outS > 0f) sHead += sg * outS * k
            speed -= speed * min(1f, dt * 0.35f)
            graze = 1f; grazeSide = sg; statGraze += dt
        }
    }

    // ------------------------------------------------------------------ ramassages
    private var twinkleAcc = 0f

    private fun pickups(dt: Float) {
        val r2 = BoatPickups.STAR_R * BoatPickups.STAR_R
        starChainT -= dt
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

    /** Étoile de mer la plus proche devant, assez dans l'axe pour aller la cueillir sans forcer, sinon -1 (pilote automatique). */
    private fun starAhead(): Int {
        var best = -1; var bd = 26f * 26f
        val fx = sin(vHead); val fz = cos(vHead)
        for (i in 0 until pk.starN) {
            if (!starOn[i]) continue
            val dx = pk.sx[i] - x; val dz = pk.sz[i] - z
            val d2 = dx * dx + dz * dz; val f = dx * fx + dz * fz
            if (d2 < bd && f > 6f && abs(dx * fz - dz * fx) < f * 0.42f) { bd = d2; best = i }
        }
        return best
    }

    private fun startDrift(dir: Int, withHop: Boolean) {
        driftDir = dir; driftT = 0f; level = 0; charge = 0f; statDrifts++; driftSteer = 0f
        android.util.Log.i("BoatGl", "drift start ${if (dir < 0) "left" else "right"}")
        if (withHop) hop()
    }

    /** Petit saut (glissade, attente de la manette). */
    private fun hop() {
        if (tu.hopH <= 0.02f) return
        hopU = 0f
        burst(x, 0.2f, z, 50, 3.2f, 3.2f, 0)
        stamp(x, z, 1.5f, 0.7f, 1f)
        BoatSound.hop()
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
        if (driftT > statLongest) statLongest = driftT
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
        if (driftDir != 0) return if (err * -driftDir > 0.05f) driftDir else 0
        if (driftOnly) return if (abs(err) > 0.17f) (if (err > 0f) -1 else 1) else 0
        autoDrift = abs(err) > 0.42f
        return if (abs(err) > 0.05f) (if (err > 0f) -1 else 1) else 0
    }

    private var autoPick = 0; private var autoHold = 0f

    /** Virage restant : changement de cap du chenal entre [a] et [b] mètres devant (rad, positif = à gauche). */
    private fun turnAhead(a: Float, b: Float): Float {
        val n = BoatTrack.n
        return wrap(BoatTrack.heading((idx + (b / BoatTrack.STEP).toInt()) % n) - BoatTrack.heading((idx + (a / BoatTrack.STEP).toInt()) % n))
    }

    /**
     * Pilote automatique à la manette : il conduit comme un joueur. Il glisse dans tout virage qui en vaut la peine, y compris
     * les grandes courbes, garde UNE glissade d'un bout à l'autre en dosant l'arc avec la croix, et lâche à la sortie.
     */
    private fun autopilotPad(dt: Float): Int {
        val n = BoatTrack.n
        val la = (idx + ((8f + speed * 0.50f) / BoatTrack.STEP).toInt()) % n
        // il vise l'axe ; en glissade, un peu à l'intérieur du virage (la corde)
        val line = driftDir * 4.5f * min(1f, driftT * 0.8f)
        var gx = BoatTrack.px[la] - BoatTrack.tz[la] * line - x; var gz = BoatTrack.pz[la] + BoatTrack.tx[la] * line - z
        var err = wrap(atan2(gx, gz) - vHead)
        val b = bubbleAhead()
        if (b >= 0) {
            val eb = wrap(atan2(pk.bx[b] - x, pk.bz[b] - z) - vHead)
            if (abs(eb) < 0.6f) { err = eb; gx = pk.bx[b] - x; gz = pk.bz[b] - z }
        } else {
            val s = starAhead()
            if (s >= 0) { gx = pk.sx[s] - x; gz = pk.sz[s] - z; err = wrap(atan2(gx, gz) - vHead) }
        }
        if (driftDir == 0) {
            autoPick = 0
            val t = turnAhead(4f, 42f)
            // (le virage commence vraiment : on part en glissade à l'entrée, pas au milieu de la ligne droite)
            if (regrip <= 0f && hopU < 0f && abs(t) > 0.42f && turnAhead(0f, 14f) * t > 0f && abs(turnAhead(0f, 14f)) > 0.06f) { autoDrift = true; return if (t > 0f) -1 else 1 }
            autoDrift = false
            return if (abs(err) > 0.05f) (if (err > 0f) -1 else 1) else 0
        }
        // courbure souhaitée, comptée positive vers l'intérieur de la glissade, en part de l'arc neutre
        val want = 2f * sin(err) / max(kotlin.math.sqrt(gx * gx + gz * gz), 4f) * -driftDir * tu.radius
        autoHold -= dt
        if (autoHold <= 0f) {
            val p = if (want > 1.22f) 1 else if (want < 0.72f) -1 else 0
            if (p != autoPick) { autoPick = p; autoHold = 0.12f }
        }
        // sortie : plus rien à tourner de ce côté (ou le chenal repart franchement de l'autre)
        val left = turnAhead(0f, 34f) * -driftDir
        if ((left < 0.16f && want < 0.35f) || left < -0.30f) autoDrift = false
        return autoPick * driftDir
    }

    // ------------------------------------------------------------------ caméra de poursuite
    private fun camera(dt: Float, pad: Boolean) {
        if (!camInit) { camHead = vHead; camSide = 0f; camInit = true }
        camHead += wrap(vHead - camHead) * (1f - exp(-dt * 4.2f))
        // (en glissade, la caméra s'ouvre un peu plus vers l'intérieur quand on resserre, revient quand on élargit)
        camSide += (driftDir * (1f + 0.30f * driftSteer) + (if (pad) 0.5f else 0.35f) * steerIn - camSide) * min(1f, dt * 3.5f)
        val fx = sin(camHead); val fz = cos(camHead); val rx = -fz; val rz = fx
        val dist = 8.4f + boost * 2.4f
        var cx = x - fx * dist - rx * camSide * 1.1f
        var cz = z - fz * dist - rz * camSide * 1.1f
        // entre de hautes parois, la caméra reste au-dessus de l'eau : jamais dans la roche ni dans la glace
        val ci = BoatTrack.nearest(cx, cz, idx); val cl = BoatTrack.lateral(cx, cz, ci); val cs = if (cl < 0f) 0 else 1
        if (BoatTrack.kind[cs][ci] == BoatTrack.CANYON || BoatTrack.kind[cs][ci] == BoatTrack.ICE || BoatTrack.kind[cs][ci] >= BoatTrack.BASALT) {
            val over = abs(cl) - (BoatTrack.edge[cs][ci] - 1.2f)
            if (over > 0f) { val back = if (cl < 0f) over else -over; cx -= BoatTrack.tz[ci] * back; cz += BoatTrack.tx[ci] * back }
        }
        camX = cx; camZ = cz
        val wy = BoatWaves.height(cx, cz, time)
        camY += ((3.5f + boost * 0.3f + wy * 0.5f + hopY * 0.35f) - camY) * min(1f, dt * 5f)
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
    private var puffD = 0f; private var puffT = 0f; private var puffS = 0f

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
            // (la gerbe grossit quand on resserre, s'affine quand on élargit)
            val hard = 1f + 0.45f * driftSteer
            driftAcc += dt * (640f + 140f * level) * hard
            while (driftAcc >= 1f) {
                driftAcc -= 1f
                val back = 0.2f + 1.3f * rf()
                emit(x - fx * back + ox * 0.6f, 0.12f + wyAt(x, z), z - fz * back + oz * 0.6f,
                    vx * 0.35f + ox * (3.5f + 5f * rf()) * hard, (2.6f + 4.4f * rf()) * hard, vz * 0.35f + oz * (3.5f + 5f * rf()) * hard,
                    0.5f + 0.45f * rf(), 0.025f + 0.05f * rf(), level, if (level > 0 && rnd.nextInt(4) == 0) 1f else 0f)
            }
            // voile d'embruns : des bouffées douces et nombreuses, qui se recouvrent, à la couleur du palier
            puffD += dt * (150f + 40f * level) * hard
            while (puffD >= 1f) {
                puffD -= 1f
                val back = -0.2f + 1.7f * rf()
                emit(x - fx * back + ox * 0.7f, 0.2f + wyAt(x, z), z - fz * back + oz * 0.7f,
                    vx * 0.45f + ox * (2.2f + 3.4f * rf()), 0.7f + 1.5f * rf(), vz * 0.45f + oz * (2.2f + 3.4f * rf()),
                    0.45f + 0.40f * rf(), 0.28f + 0.26f * rf(), level, 2f)
            }
            stamp(x - fx * 0.9f + ox * 1.5f, z - fz * 0.9f + oz * 1.5f, 1.1f * hard, 4.2f * dt, 0f)
        }
        // le long d'une berge : petite gerbe côté rivage
        if (graze > 0.5f && !air && sp > 0.3f) {
            steerAcc += dt * 120f
            while (steerAcc >= 1f) {
                steerAcc -= 1f
                // (la droite du chenal, pas celle de la coque, qui est de travers)
                val bx = -BoatTrack.tz[idx] * grazeSide; val bz = BoatTrack.tx[idx] * grazeSide; val back = (rf() - 0.6f) * 2f
                emit(x + bx * 1.1f - sin(vHead) * back, 0.15f + wyAt(x, z), z + bz * 1.1f - cos(vHead) * back,
                    vx * 0.5f - bx * (0.8f + 1.6f * rf()), 1.8f + 2.4f * rf(), vz * 0.5f - bz * (0.8f + 1.6f * rf()),
                    0.35f + 0.25f * rf(), 0.024f + 0.04f * rf(), 0, 0f)
            }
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
        // turbo : grande queue de coq derrière le moteur
        if (boost > 0.03f) {
            tailAcc += dt * 800f * boost
            while (tailAcc >= 1f) {
                tailAcc -= 1f
                emit(stx + rx * (rf() - 0.5f) * 0.6f, 0.2f, stz + rz * (rf() - 0.5f) * 0.6f,
                    vx * 0.45f + rx * (rf() - 0.5f) * 3.4f, 5.5f + 6f * rf(), vz * 0.45f + rz * (rf() - 0.5f) * 3.4f,
                    0.7f + 0.5f * rf(), 0.03f + 0.06f * rf(), if (rnd.nextInt(3) == 0) boostLevel else 0, if (rnd.nextInt(5) == 0) 1f else 0f)
            }
        }
        if (boost > 0.03f) {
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
        fly(dt)
    }

    /** Vol des gouttes, des embruns et des papiers. */
    private fun fly(dt: Float) {
        for (i in 0 until MAXP) {
            if (pLife[i] >= pTtl[i]) continue
            pLife[i] += dt
            val mist = pGlow[i] > 1.5f       // brume : légère, freinée par l'air
            val paper = pGlow[i] == PAPER
            val light = pGlow[i] == EMBER || pGlow[i] == FIRE || pGlow[i] >= STEAM
            pVy[i] -= (if (light) -0.25f else if (paper) 5.2f else if (mist) 6.5f else 13f) * dt
            val d = 1f - dt * (if (light) 0.5f else if (mist) 1.7f else if (paper) 1.3f else 0.6f)
            if (paper) pVy[i] *= 1f - 2.6f * dt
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
