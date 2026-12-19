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
//
// En plus : la « bulle surprise ». Une très grosse bulle dorée monte se poser au milieu de l'écran avec
// un canard de bain dedans ; il faut la toucher dix fois. Chaque toucher allume une perle de sa couronne,
// la gonfle un peu et excite le canard ; au dixième elle éclate en fête et le canard s'envole. Elle a sa
// propre place (les 7 bulles normales continuent comme avant) et ne coûte rien si on l'ignore : elle
// repart doucement vers le haut.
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

    /**
     * Rayon affiché : la grosse bulle rapetisse un peu à chaque toucher et se déforme comme de la gelée ;
     * la bulle surprise, elle, gonfle à chaque toucher (on la sent se tendre).
     */
    fun drawR(): Float = if (kind == KIND_TREASURE) r * (1f + 0.022f * hits) * (1f + 0.20f * sq) else r * (1f - 0.07f * hits) * (1f + 0.24f * sq)

    companion object { const val KIND_GAME = 0; const val KIND_FAR = 1; const val KIND_SHOW = 2; const val KIND_TREASURE = 3 }
}

/** Film d'une bulle qui se déchire (quelques dixièmes de seconde après le toucher). */
internal class PopFx {
    var active = false
    var x = 0f; var y = 0f; var r = 0f
    var seed = 0f; var hue = 0f; var giant = false; var wob = 0f
    var treasure = false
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
        /** Confetti : petit rectangle de papier qui tournoie en tombant. */
        const val K_CONF = 4f

        const val HIT_MISS = 0; const val HIT_NORMAL = 1; const val HIT_GIANT = 2
        /** Toucher encaissé par une grosse bulle qui n'éclate pas encore. */
        const val HIT_GIANT_TAP = 3
        /** Touchers nécessaires pour faire éclater une grosse bulle. */
        const val GIANT_HITS = 5
        private const val GIANT_CHANCE = 0.14f

        /** Toucher encaissé par la bulle surprise (elle tient encore) / dixième toucher : elle éclate. */
        const val HIT_TREASURE_TAP = 4; const val HIT_TREASURE = 5
        /** Touchers nécessaires pour faire éclater la bulle surprise. */
        const val TREASURE_HITS = 10
        const val T_OFF = 0; const val T_RISE = 1; const val T_HOVER = 2; const val T_LEAVE = 3
        /** Le canard : dans sa bulle, libéré (il fait la fête sur place), ou en train de s'envoler. */
        const val DUCK_NONE = 0; const val DUCK_IN = 1; const val DUCK_PARTY = 2; const val DUCK_FLY = 3
        /** Le canard de l'écran de fin : il danse sur la bulle du score (record) ou vient encourager (zéro point). */
        const val DUCK_STAGE = 4
        /** Bulles de l'écran de fin : celle du score, puis cinq pour les meilleurs scores. */
        const val STAGE = 6
        private const val PARTY_S = 1.25f
        private const val FLY_S = 0.80f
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

    // ---- bulle surprise (une seule à la fois, hors des 7 places de jeu)
    val tb = Bubble().also { it.kind = Bubble.KIND_TREASURE }
    var tState = T_OFF; private set
    /** Pas de bulle surprise (dessin de secours sans shaders : on ne pourrait pas la montrer). */
    @Volatile var noTreasure = false
    private var tNext = 0f                       // secondes de jeu avant la prochaine
    private var tStay = 0f                       // secondes avant qu'elle ne reparte si on la laisse tranquille
    private var tHomeFx = 0.5f; private var tHomeFy = 0.47f
    private var tBaseY = 0f; private var tLeaveV = 0f
    private var tNudge = 0f
    /** Perle qui vient de s'allumer : 1 → 0 (elle gonfle puis reprend sa taille). */
    var tSegPulse = 0f; private set
    /** Tant qu'elle n'a pas été touchée : onde qui se resserre vers elle (0 → 1 en boucle), « touche-moi ». */
    var tInvite = 0f; private set
    /** Centre du dernier éclatement de bulle surprise (pour le « +15 » de l'écran). */
    var lastX = 0f; private set
    var lastY = 0f; private set

    // ---- le canard (pose finale lue par le rendu ; unités : pixels et radians, y de l'écran vers le bas)
    var duck = DUCK_NONE; private set
    var duckX = 0f; private set
    var duckY = 0f; private set
    var duckS = 0f; private set                  // demi-taille
    var duckRot = 0f; private set                // penché vers la gauche si positif
    var duckSq = 0f; private set                 // écrasé (> 0) ou étiré (< 0)
    var duckFace = 1f; private set               // 1 = regarde à droite, -1 = à gauche
    var duckBeak = 0f; private set               // bec ouvert 0..1
    var duckHappy = 0f; private set              // yeux rieurs (> 0)
    var duckBlink = 0f; private set              // > 0 : œil fermé
    var duckWing = 0f; private set               // aile levée (radians)
    var duckAlpha = 1f; private set
    /** Rayons de fête derrière le canard libéré (0..1). */
    var duckRays = 0f; private set
    // canard dans la bulle : décalage (en rayons), rotation (degrés) et écrasement sur ressorts
    private var dOx = 0f; private var dOy = 0f; private var dVx = 0f; private var dVy = 0f
    private var dRot = 0f; private var dRotV = 0f; private var dSpin = 0f
    private var dSq = 0f; private var dSqV = 0f
    private var dBob = 0f; private var dFlapKick = 0f; private var dNextBlink = 2f
    // canard libéré
    private var fT = 0f; private var fX0 = 0f; private var fY0 = 0f; private var fR = 0f; private var fDir = 1f
    private var fX1 = 0f; private var fY1 = 0f; private var fEmit = 0f; private var fFire = 0; private var fFireT = 0f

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
        // (bulle surprise : même place relative, à la taille du nouvel écran)
        if (tState != T_OFF) { tb.r = treasureR(); if (tState != T_RISE && tState != T_LEAVE) tBaseY = h * tHomeFy }
        initAmbient()
    }

    fun toMenu() {
        mode = MODE_MENU
        urgent = false
        trans = 1f; transCard = -1
        for (i in 0 until SLOTS) bubbles[i].active = false
        tState = T_OFF; tb.active = false; duck = DUCK_NONE; duckRays = 0f; fFire = 0
        for (i in SLOTS + FAR until MAX_BUBBLES) { val b = bubbles[i]; if (!b.active || b.fade < 1f) spawnShow(b, scatter = true) }
        stageClear()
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
        stageClear()
        // la première bulle surprise arrive tôt, à chaque partie : même une partie de 10 s la voit passer
        tState = T_OFF; tb.active = false; duck = DUCK_NONE; duckRays = 0f; fFire = 0
        tNext = 3.2f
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
        // la bulle surprise éclate elle aussi, et son canard s'envole sans attendre
        if (tState != T_OFF) {
            burst(tb, tb.x, tb.y - tb.r * 0.4f, light = true)
            tState = T_OFF; tb.active = false
            startFly(tb.x, tb.y, tb.r, if (tb.x < w * 0.5f) 1f else -1f)
        }
        // (deux bulles « vitrine » seulement : l'écran de fin a déjà les siennes, celles du score et des records)
        for (i in SLOTS + FAR until MAX_BUBBLES) { if (i < SLOTS + FAR + 2) spawnShow(bubbles[i], scatter = false) else bubbles[i].active = false }
    }

    /** Nouveau record : quelques gerbes d'étoiles réparties sur l'écran. */
    fun celebrate() { celebrateLeft = 6; celebrateT = 0f }

    fun setCard(i: Int, l: Float, t: Float, r: Float, b: Float) {
        cards[i * 4] = l; cards[i * 4 + 1] = t; cards[i * 4 + 2] = r; cards[i * 4 + 3] = b
    }
    fun cardKnown(i: Int) = cards[i * 4 + 2] - cards[i * 4] > 1f

    // ------------------------------------------------------------------ écran de fin : bulles de scène

    // Bulles de l'écran de fin (0 = celle du score, 1 à 5 = meilleurs scores). L'écran donne leur place et leur
    // taille à chaque image ; le monde ajoute le tremblement, l'écrasement élastique et l'éclair du film.
    val stX = FloatArray(STAGE); val stY = FloatArray(STAGE); val stR = FloatArray(STAGE)
    val stHue = FloatArray(STAGE); val stKind = FloatArray(STAGE)
    val stSeed = FloatArray(STAGE) { 0.11f + 0.153f * it }
    val stWob = FloatArray(STAGE); val stGlint = FloatArray(STAGE)
    private val stSq = FloatArray(STAGE); private val stSqV = FloatArray(STAGE)
    /** Rayons de fête derrière la bulle du score (0..1). */
    var stageRaysAmt = 0f; private set
    private var stageRaysOn = false
    private var sdMode = 0; private var sdX = 0f; private var sdY = 0f; private var sdS = 0f
    private var sdT = 0f; private var sdEmit = 0f

    /** Place la bulle de scène [i] ([kind] : 0 = irisée, 2 = dorée) ; rayon nul = pas de bulle. */
    fun stagePlace(i: Int, x: Float, y: Float, r: Float, hue: Float, kind: Float) {
        stX[i] = x; stY[i] = y; stR[i] = r; stHue[i] = hue; stKind[i] = kind
    }
    fun stageDrawR(i: Int): Float = stR[i] * (1f + 0.20f * stSq[i])

    /** Petit choc sur la bulle [i] : elle s'écrase, tremblote et son film s'illumine. */
    fun stagePoke(i: Int, power: Float) {
        stSqV[i] -= 3.4f * power
        stWob[i] = min(0.11f, stWob[i] + 0.05f * power)
        stGlint[i] = min(1f, stGlint[i] + 0.55f * power)
    }

    /** Toucher sur l'écran de fin : renvoie la bulle de scène touchée (-1 : aucune, juste un rond de lumière). */
    fun stageTap(tx: Float, ty: Float): Int {
        if (mode != MODE_OVER) return -1
        for (i in 0 until STAGE) {
            val r = stR[i]
            if (r < 4f * dp) continue
            val dx = tx - stX[i]; val dy = ty - stY[i]
            if (dx * dx + dy * dy > r * r * 1.1f) continue
            stagePoke(i, 1f)
            emit(K_RING, stX[i], stY[i], 0f, 0f, r, 0.30f, 1f, 1f, 1f, 0.45f, 0f, 0f, r * 1.2f, 0.085f)
            for (k in 0 until 7) {
                val a = rnd.nextFloat() * 6.2832f
                val sp = max(120f * dp, r * (1.4f + 1.6f * rnd.nextFloat()))
                emit(K_DROP, stX[i] + cos(a) * r * 0.95f, stY[i] + sin(a) * r * 0.95f, cos(a) * sp, sin(a) * sp - 60f * dp,
                    (1.7f + 2.0f * rnd.nextFloat()) * dp, 0.40f + 0.30f * rnd.nextFloat(), 0.90f, 0.96f, 1f, 0.95f, 780f * dp, 2.4f, 0f, 0f)
            }
            return i
        }
        emit(K_RING, tx, ty, 0f, 0f, 9f * dp, 0.26f, 1f, 1f, 1f, 0.24f, 0f, 0f, 95f * dp, 0.12f)
        return -1
    }

    /** Gerbe autour de la bulle [i] (elle n'éclate pas) : onde, lueur, gouttelettes et [n] étoiles. */
    fun stageSparkle(i: Int, n: Int) {
        val x = stX[i]; val y = stY[i]; val r = stR[i]
        if (r <= 0f) return
        emit(K_RING, x, y, 0f, 0f, r, 0.55f, 1f, 0.92f, 0.62f, 0.60f, 0f, 0f, r * 1.7f, 0.07f)
        emit(K_GLOW, x, y, 0f, 0f, r * 1.3f, 0.26f, 1f, 1f, 1f, 0.36f, 0f, 0f, r * 1.4f, 0f)
        for (k in 0 until 18) {
            val a = (k + rnd.nextFloat()) / 18f * 6.2832f
            val sp = max(150f * dp, r * (1.5f + 1.8f * rnd.nextFloat()))
            hsv(k / 18f, 0.50f, 1f)
            emit(K_DROP, x + cos(a) * r * 0.95f, y + sin(a) * r * 0.95f, cos(a) * sp, sin(a) * sp - 70f * dp,
                (2.0f + 2.4f * rnd.nextFloat()) * dp, 0.45f + 0.35f * rnd.nextFloat(), hr, hg, hb, 0.95f, 780f * dp, 2.4f, 0f, 0f)
        }
        starBurst(x, y, r * 1.1f, n)
    }

    /** Pluie de confettis qui tombe du haut de l'écran (record). */
    fun stageConfetti(n: Int) {
        for (k in 0 until n) {
            hsv(rnd.nextInt(7) / 7f + 0.02f, 0.62f, 1f)
            emit(K_CONF, w * rnd.nextFloat(), -12f * dp - h * 0.12f * rnd.nextFloat(), (rnd.nextFloat() - 0.5f) * 90f * dp,
                (90f + 150f * rnd.nextFloat()) * dp, (4.5f + 3.5f * rnd.nextFloat()) * dp, 3.0f + 1.4f * rnd.nextFloat(),
                hr, hg, hb, 1f, 150f * dp, 0.9f, 0f, rnd.nextFloat())
        }
    }

    fun stageRays(on: Boolean) { stageRaysOn = on }

    /** Le canard de l'écran de fin ([mode] 1 = il danse, 2 = il encourage) autour du point (x, y), demi-taille [s]. */
    fun stageDuck(mode: Int, x: Float, y: Float, s: Float) { sdMode = mode; sdX = x; sdY = y; sdS = s }

    fun stageClear() {
        for (i in 0 until STAGE) { stR[i] = 0f; stSq[i] = 0f; stSqV[i] = 0f; stWob[i] = 0f; stGlint[i] = 0f }
        stageRaysOn = false; stageRaysAmt = 0f; sdMode = 0
        if (duck == DUCK_STAGE) duck = DUCK_NONE
    }

    private fun updateStage(dt: Float) {
        for (i in 0 until STAGE) {
            stSqV[i] += (-240f * stSq[i] - 8f * stSqV[i]) * dt
            stSq[i] = (stSq[i] + stSqV[i] * dt).coerceIn(-1f, 1f)
            stWob[i] += (0f - stWob[i]) * min(1f, dt * 2.2f)
            stGlint[i] = max(0f, stGlint[i] - dt * 2.6f)
        }
        stageRaysAmt += ((if (stageRaysOn && mode == MODE_OVER) 1f else 0f) - stageRaysAmt) * min(1f, dt * 3f)
        if (mode != MODE_OVER || sdMode == 0) { if (duck == DUCK_STAGE) duck = DUCK_NONE; return }
        if (duck != DUCK_NONE && duck != DUCK_STAGE) return      // (le canard de la partie finit d'abord de s'envoler)
        if (duck != DUCK_STAGE) { duck = DUCK_STAGE; sdT = 0f; sdEmit = 0f }
        sdT += dt
        val s = sdS
        val arrive = min(1f, sdT / 0.75f); val ae = easeOutBack(arrive)
        duckAlpha = 1f; duckRays = 0f
        if (sdMode == 1) {
            // record : il tombe du ciel sur la bulle et danse dessus en semant des étoiles
            val hop = kotlin.math.abs(sin(sdT * 5.4f))
            duckX = sdX + sin(sdT * 2.7f) * s * 0.30f
            duckY = sdY - hop * s * 0.60f * arrive - (1f - ae) * (sdY + s * 3f)
            duckS = s * (1f + 0.05f * sin(sdT * 10.8f))
            duckRot = sin(sdT * 5.4f) * 0.22f
            duckSq = 0.13f * cos(sdT * 10.8f)
            duckFace = if (sin(sdT * 1.35f) >= 0f) 1f else -1f
            duckBeak = 0.70f + 0.30f * sin(sdT * 22f); duckHappy = 1f; duckBlink = 0f
            duckWing = 0.60f + 0.60f * sin(sdT * 34f)
            sdEmit -= dt
            if (sdEmit <= 0f && arrive >= 1f) {
                sdEmit = 0.16f
                val a = rnd.nextFloat() * 6.2832f
                hsv(rnd.nextFloat(), 0.45f, 1f)
                emit(K_STAR, duckX + cos(a) * s * 1.3f, duckY + sin(a) * s * 1.1f, cos(a) * 50f * dp, sin(a) * 50f * dp - 50f * dp,
                    (6f + 6f * rnd.nextFloat()) * dp, 0.7f + 0.4f * rnd.nextFloat(), hr, hg, hb, 1f, 220f * dp, 1.6f, 0f, rnd.nextFloat())
            }
        } else {
            // zéro point : il arrive en flottant, regarde la bulle, penche la tête et fait coucou de l'aile
            duckX = sdX + (1f - ae) * s * 7f
            duckY = sdY + sin(sdT * 1.9f) * s * 0.12f
            duckS = s
            duckRot = sin(sdT * 1.25f) * 0.16f
            duckSq = 0.05f * sin(sdT * 3.8f)
            duckFace = -1f
            val cyc = sdT % 3.6f
            duckBeak = if (cyc > 2.2f && cyc < 2.9f) 0.6f + 0.3f * sin(sdT * 20f) else 0f
            duckHappy = 0.35f
            duckBlink = if (sdT % 2.7f < 0.13f) 0.1f else 0f
            duckWing = if (cyc < 1.3f) 0.55f + 0.55f * sin(sdT * 13f) else 0.08f
        }
    }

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
        // la bulle surprise : même règle (la plus proche du doigt, en proportion de son rayon)
        if (tState != T_OFF && tb.active) {
            val dx = tx - tb.x; val dy = ty - tb.y
            val d = sqrt(dx * dx + dy * dy)
            val br = tb.drawR()
            if (d <= br * 1.15f + 8f * dp && d / br < bestD) {
                if (tb.hits < TREASURE_HITS - 1) { hitTreasure(tx, ty); lastHits = tb.hits; return HIT_TREASURE_TAP }
                burstTreasure(tx, ty)
                return HIT_TREASURE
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
        dim += ((if (mode == MODE_OVER) 0.72f else 0f) - dim) * min(1f, dt * 4f)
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

        updateTreasure(dt)
        updateStage(dt)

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

    // ------------------------------------------------------------------ bulle surprise

    /** Rayon de la bulle surprise : ~225 dp de diamètre (plus que la plus grosse des bulles à étoile), moins sur un petit écran. */
    private fun treasureR(): Float = min(112f * dp, min(w, h) * 0.30f)

    private fun spawnTreasure() {
        val b = tb
        b.active = true; b.giant = false
        b.r = treasureR()
        // là où il y a la place pour elle ET sa couronne : presque au milieu sur un téléphone tenu droit, plus libre en paysage
        val room = (0.5f - b.r * 1.55f / w).coerceIn(0f, 0.16f)
        tHomeFx = 0.5f + (rnd.nextFloat() * 2f - 1f) * room
        tHomeFy = if (w > h) 0.57f else 0.44f + 0.06f * rnd.nextFloat()
        b.seed = rnd.nextFloat(); b.hue = 0.12f
        b.age = 0f; b.wob = 0.04f; b.alpha = 1f; b.fade = 1f; b.blur = 0f
        b.kx = 0f; b.ky = 0f; b.kvx = 0f; b.kvy = 0f
        b.hits = 0; b.sq = 0f; b.sqv = 0f; b.glint = 0f
        b.delayMs = 0f; b.progress = 0f
        tBaseY = h + b.r * 1.5f; tLeaveV = 0f
        b.x = w * tHomeFx; b.y = tBaseY
        tState = T_RISE; tStay = 13f; tSegPulse = 0f; tInvite = 0f; tNudge = 1.4f
        duck = DUCK_IN; duckAlpha = 1f; duckRays = 0f; duckFace = if (tHomeFx < 0.5f) 1f else -1f
        dOx = 0f; dOy = 0.5f; dVx = 0f; dVy = 0f; dRot = 0f; dRotV = 0f; dSpin = 0f; dSq = 0f; dSqV = 0f
        dBob = 0f; dFlapKick = 0f; dNextBlink = 1.5f
        duckBeak = 0f; duckHappy = 0f; duckBlink = 0f
    }

    /**
     * Toucher sur la bulle surprise qui tient encore : elle s'écrase et rebondit, gonfle d'un cran, une perle de sa
     * couronne s'allume ; le canard sursaute, couine (bec ouvert, yeux rieurs), bat de l'aile et se tourne vers le
     * doigt. Plus on approche du dixième toucher, plus tout s'emballe (pirouettes du canard à la fin).
     */
    private fun hitTreasure(tx: Float, ty: Float) {
        val b = tb
        b.hits++
        val k = b.hits / (TREASURE_HITS - 1f)
        b.sqv -= 8.5f + 4.5f * k
        b.wob = min(0.085f, b.wob + 0.035f + 0.02f * k)
        b.glint = 0.55f
        tSegPulse = 1f
        tStay = max(tStay, 6.5f)
        val r = b.drawR()
        var dx = b.x - tx; var dy = b.y - ty
        val dl = sqrt(dx * dx + dy * dy)
        if (dl > 1f) { dx /= dl; dy /= dl } else { dx = 0f; dy = -1f }
        b.kvx += dx * 150f * dp; b.kvy += dy * 190f * dp
        // le canard : petit bond à l'opposé du doigt, coup de rein, couic
        dVx += dx * (1.3f + 0.9f * k); dVy += dy * (1.3f + 0.9f * k) - 1.6f
        dRotV += (if (rnd.nextBoolean()) 1f else -1f) * (220f + 260f * k)
        if (b.hits >= 7) dSpin = (if (dRotV > 0f) 360f else -360f)        // les trois derniers : une pirouette entière
        dSqV += 7f + 3f * k
        duckBeak = 1f; duckHappy = 0.42f; dFlapKick = 1f
        if (kotlin.math.abs(tx - b.x) > b.r * 0.12f) duckFace = if (tx > b.x) 1f else -1f
        // onde dorée + éclat sous le doigt
        emit(K_RING, tx, ty, 0f, 0f, r * 0.16f, 0.34f, 1f, 0.93f, 0.62f, 0.65f, 0f, 0f, r * 1.3f, 0.075f)
        emit(K_GLOW, tx, ty, 0f, 0f, r * 0.42f, 0.16f, 1f, 0.92f, 0.70f, 0.34f, 0f, 0f, r * 0.5f, 0f)
        // gouttelettes arc-en-ciel
        val n = 8 + b.hits
        for (j in 0 until n) {
            val a = (j + rnd.nextFloat() * 0.7f) / n * 6.2832f
            val ox = cos(a); val oy = sin(a)
            var vx = ox - dx * 0.9f; var vy = oy - dy * 0.9f
            val vl = max(0.2f, sqrt(vx * vx + vy * vy)); vx /= vl; vy /= vl
            val sp = r * (1.7f + 1.9f * rnd.nextFloat())
            hsv(j.toFloat() / n + 0.1f * b.hits, 0.5f, 1f)
            emit(K_DROP, tx + ox * r * 0.08f, ty + oy * r * 0.08f, vx * sp, vy * sp - 40f * dp,
                (1.6f + 1.7f * rnd.nextFloat()) * dp, 0.32f + 0.22f * rnd.nextFloat(), hr, hg, hb, 0.9f, 620f * dp, 2.6f, 0f, 0f)
        }
        // la perle qui s'allume : petite gerbe d'étoiles à sa place sur la couronne (la première est en haut, puis dans le sens des aiguilles)
        val sa = (b.hits - 0.5f) / TREASURE_HITS * 6.2832f
        val sx = b.x + sin(sa) * r * 1.19f; val sy = b.y - cos(sa) * r * 1.19f
        hsv((b.hits - 1f) / TREASURE_HITS, 0.45f, 1f)
        emit(K_GLOW, sx, sy, 0f, 0f, r * 0.30f, 0.30f, hr, hg, hb, 0.55f, 0f, 0f, r * 0.3f, 0f)
        for (j in 0 until 5) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = (60f + 90f * rnd.nextFloat()) * dp
            emit(K_STAR, sx, sy, cos(a) * sp, sin(a) * sp - 30f * dp, (5f + 5f * rnd.nextFloat()) * dp, 0.45f + 0.3f * rnd.nextFloat(),
                hr, hg, hb, 1f, 200f * dp, 2.2f, 0f, rnd.nextFloat())
        }
        shove(b, r * 2.4f, 0.05f, 150f * dp, 1f)
    }

    /** Dixième toucher : la bulle éclate en fête (ondes, étoiles, confettis, éclair), le canard est libre. */
    private fun burstTreasure(tx: Float, ty: Float) {
        val b = tb
        b.hits = TREASURE_HITS
        val cx = b.x; val cy = b.y; val r = b.drawR()
        lastX = cx; lastY = cy
        burst(b, tx, ty, light = false)
        emit(K_RING, cx, cy, 0f, 0f, r * 0.8f, 0.60f, 1f, 0.86f, 0.45f, 0.70f, 0f, 0f, r * 3.2f, 0.07f)
        emit(K_RING, cx, cy, 0f, 0f, r * 0.5f, 0.80f, 1f, 0.70f, 0.90f, 0.50f, 0f, 0f, r * 2.8f, 0.05f)
        emit(K_RING, cx, cy, 0f, 0f, r * 0.3f, 1.00f, 0.65f, 0.95f, 1f, 0.40f, 0f, 0f, r * 2.6f, 0.04f)
        emit(K_GLOW, cx, cy, 0f, 0f, r * 1.8f, 0.30f, 1f, 0.95f, 0.75f, 0.55f, 0f, 0f, r * 2.2f, 0f)
        starBurst(cx, cy, r, 26)
        // confettis : une gerbe vers le haut qui retombe en tournoyant
        for (k in 0 until 64) {
            val a = -1.5708f + (rnd.nextFloat() - 0.5f) * 3.6f
            val sp = (260f + 520f * rnd.nextFloat()) * dp
            hsv(rnd.nextInt(7) / 7f + 0.02f, 0.62f, 1f)
            emit(K_CONF, cx + (rnd.nextFloat() - 0.5f) * r, cy + (rnd.nextFloat() - 0.5f) * r * 0.6f, cos(a) * sp, sin(a) * sp - 120f * dp,
                (4.5f + 3.5f * rnd.nextFloat()) * dp, 1.5f + 1.1f * rnd.nextFloat(), hr, hg, hb, 1f, 520f * dp, 1.7f, 0f, rnd.nextFloat())
        }
        flash = 1.25f
        shove(b, r * 5f, 0.09f, 420f * dp, 2f)
        tState = T_OFF; b.active = false
        tNext = 20f + 8f * rnd.nextFloat()
        // le canard jaillit de la bulle
        duck = DUCK_PARTY; fT = 0f; fX0 = cx; fY0 = cy; fR = b.r; fEmit = 0f
        fDir = if (cx < w * 0.5f) 1f else -1f
        fFire = 4; fFireT = 0.22f
        duckFace = fDir; duckAlpha = 1f
    }

    /** Le canard s'envole depuis (x, y) : petit élan vers le bas, puis il file vers le haut de l'écran en semant des étoiles. */
    private fun startFly(x: Float, y: Float, r: Float, dir: Float) {
        duck = DUCK_FLY; fT = 0f; fX1 = x; fY1 = y; fR = r; fEmit = 0f
        fDir = dir
        duckFace = fDir; duckRays = 0f; duckAlpha = 1f
    }

    /** Les voisines sentent le choc (bulle surprise touchée ou éclatée). */
    private fun shove(b: Bubble, reach: Float, wobK: Float, push: Float, pow: Float) {
        for (i in 0 until MAX_BUBBLES) {
            val o = bubbles[i]
            if (!o.active || o.kind == Bubble.KIND_FAR || o.r <= 0f) continue
            val ex = o.x - b.x; val ey = o.y - b.y
            val d = sqrt(ex * ex + ey * ey)
            if (d > reach + o.r || d < 1f) continue
            val s = 1f - d / (reach + o.r)
            val k = if (pow > 1.5f) s * s * 1.8f else s
            o.wob = min(0.11f, o.wob + wobK * k)
            o.kvx += ex / d * k * push; o.kvy += ey / d * k * push
        }
    }

    private fun easeOutBack(t: Float): Float { val u = t - 1f; return 1f + 2.4f * u * u * u + 1.4f * u * u }

    private fun updateTreasure(dt: Float) {
        // ---- arrivée de la prochaine (seulement en jeu, jamais deux à la fois, jamais pendant la fête du canard)
        if (mode == MODE_PLAY && tState == T_OFF && duck == DUCK_NONE && !noTreasure) {
            tNext -= dt
            if (tNext <= 0f) spawnTreasure()
        }
        tSegPulse = max(0f, tSegPulse - dt * 2.6f)

        if (tState != T_OFF) {
            val b = tb
            b.age += dt
            val homeY = h * tHomeFy
            when (tState) {
                T_RISE -> {
                    tBaseY += (homeY - tBaseY) * min(1f, dt * 2.6f)
                    if (tBaseY - homeY < 2f * dp) tState = T_HOVER
                }
                T_HOVER -> {
                    tBaseY += (homeY - tBaseY) * min(1f, dt * 2.6f)
                    tStay -= dt
                    if (tStay <= 0f) { tState = T_LEAVE; tLeaveV = 0f }
                }
                else -> {
                    // on l'a laissée tranquille : elle repart doucement vers le haut, sans rien coûter
                    tLeaveV = min(420f * dp, tLeaveV + 300f * dp * dt)
                    tBaseY -= tLeaveV * dt
                }
            }
            b.kvx += (-60f * b.kx - 8f * b.kvx) * dt
            b.kvy += (-60f * b.ky - 8f * b.kvy) * dt
            b.kx += b.kvx * dt; b.ky += b.kvy * dt
            b.sqv += (-230f * b.sq - 8.5f * b.sqv) * dt
            b.sq = (b.sq + b.sqv * dt).coerceIn(-1f, 1f)
            b.glint = max(0f, b.glint - dt * 3.2f)
            val e = b.hits / TREASURE_HITS.toFloat()
            // tension : plus elle a encaissé de touchers, plus son film tremble tout seul
            val rest = 0.010f + 0.030f * e * e
            b.wob += (rest - b.wob) * min(1f, dt * 2.6f)
            // tant qu'on ne l'a pas touchée : elle se trémousse de temps en temps et une onde se resserre vers elle
            if (b.hits == 0) {
                tInvite += dt / 1.5f; if (tInvite >= 1f) tInvite -= 1f
                tNudge -= dt
                if (tNudge <= 0f) { tNudge = 1.9f; b.sqv -= 3.2f; dVy -= 1.1f; dFlapKick = 0.8f; duckBeak = 0.7f }
            } else tInvite = 0f
            b.x = (w * tHomeFx + sin(b.age * 0.55f) * 9f * dp).coerceIn(b.r * 1.45f, max(b.r * 1.45f, w - b.r * 1.45f)) + b.kx
            b.y = tBaseY + sin(b.age * 0.8f + 1f) * 9f * dp + b.ky
            if (tState == T_LEAVE && b.y < -b.r * 1.6f) {
                tState = T_OFF; b.active = false; duck = DUCK_NONE
                tNext = 13f + 6f * rnd.nextFloat()
            }

            // ---- le canard dans sa bulle
            if (duck == DUCK_IN) {
                dVx += (-85f * dOx - 7f * dVx) * dt; dVy += (-85f * dOy - 7f * dVy) * dt
                dOx += dVx * dt; dOy += dVy * dt
                val ol = sqrt(dOx * dOx + dOy * dOy)
                if (ol > 0.30f) { dOx *= 0.30f / ol; dOy *= 0.30f / ol; dVx *= 0.5f; dVy *= 0.5f }
                dRotV += (-70f * dRot - 6f * dRotV) * dt
                dRot += dRotV * dt
                if (dSpin != 0f) {
                    val st = (if (dSpin > 0f) 1f else -1f) * 900f * dt
                    dSpin = if (kotlin.math.abs(dSpin) <= kotlin.math.abs(st)) 0f else dSpin - st
                }
                dSqV += (-250f * dSq - 10f * dSqV) * dt
                dSq = (dSq + dSqV * dt).coerceIn(-0.6f, 0.6f)
                duckBeak = max(0f, duckBeak - dt * 3.6f)
                duckHappy = max(0f, duckHappy - dt)
                dFlapKick = max(0f, dFlapKick - dt * 2.4f)
                dNextBlink -= dt
                if (dNextBlink <= 0f) { duckBlink = 0.13f; dNextBlink = 1.6f + 2.6f * rnd.nextFloat() }
                duckBlink = max(0f, duckBlink - dt)
                // il se balance comme sur l'eau, de plus en plus vite quand la bulle se tend ; au bout il bat des ailes sans arrêt
                dBob += dt * (2.1f + 6.5f * e * e)
                val flapAmt = max(dFlapKick, ((e - 0.55f) / 0.35f).coerceIn(0f, 1f))
                duckWing = flapAmt * (0.55f + 0.55f * sin(time * 34f))
                if (e >= 0.8f) { duckBeak = max(duckBeak, 0.55f + 0.25f * sin(time * 17f)); duckHappy = max(duckHappy, 0.05f) }
                if (tState == T_LEAVE) duckWing = 0.5f + 0.5f * sin(time * 12f)          // au revoir de l'aile
                val rr = b.r
                duckX = b.x + dOx * rr
                duckY = b.y + (dOy + sin(dBob) * (0.030f + 0.040f * e)) * rr
                duckS = rr * 0.56f * (1f + 0.10f * b.sq)
                duckRot = (dRot + dSpin + sin(dBob * 0.5f + 1f) * (5f + 8f * e)) * 0.0174533f
                duckSq = dSq
                duckAlpha = 1f; duckRays = 0f
            }
        }

        // ---- le canard libéré
        if (duck == DUCK_PARTY) {
            fT += dt
            val up = easeOutBack(min(1f, fT / 0.34f))
            // il jaillit vers le haut en faisant un tour sur lui-même, grossit, puis danse sur place devant des rayons
            duckX = fX0 + sin(fT * 7f) * fR * 0.05f * min(1f, fT)
            duckY = fY0 - up * fR * 0.42f + sin(fT * 10f) * fR * 0.035f
            val grow = min(1f, fT / 0.45f)
            duckS = fR * 0.56f * (1f + 0.50f * (1f - (1f - grow) * (1f - grow)) + 0.10f * sin(fT * 20f) * (1f - grow))
            val flip = min(1f, fT / 0.5f); val fe = 1f - (1f - flip) * (1f - flip) * (1f - flip)
            duckRot = (-fDir * 360f * fe + sin(fT * 13f) * 11f * (if (fT > 0.5f) 1f else 0f)) * 0.0174533f
            duckSq = 0.10f * sin(fT * 13f * 2f)
            duckBeak = 0.75f + 0.25f * sin(fT * 26f); duckHappy = 1f; duckBlink = 0f
            duckWing = 0.60f + 0.60f * sin(fT * 38f)
            duckRays = min(1f, fT / 0.30f) * (1f - ((fT - (PARTY_S - 0.25f)) / 0.25f).coerceIn(0f, 1f))
            duckAlpha = 1f
            fEmit -= dt
            if (fEmit <= 0f) {
                fEmit = 0.07f
                val a = rnd.nextFloat() * 6.2832f; val rad = duckS * (1.1f + 0.5f * rnd.nextFloat())
                hsv(rnd.nextFloat(), 0.35f, 1f)
                emit(K_STAR, duckX + cos(a) * rad, duckY + sin(a) * rad, cos(a) * 60f * dp, sin(a) * 60f * dp - 40f * dp,
                    (6f + 6f * rnd.nextFloat()) * dp, 0.55f + 0.3f * rnd.nextFloat(), hr, hg, hb, 1f, 120f * dp, 1.8f, 0f, rnd.nextFloat())
            }
            if (fT >= PARTY_S) startFly(duckX, duckY, fR, fDir)
        } else if (duck == DUCK_FLY) {
            fT += dt
            val u = min(1f, fT / FLY_S)
            // courbe : il prend son élan vers le bas puis file vers le haut, sur le côté où il y a de la place
            val e2 = u * u * (3f - 2f * u)
            val cxp = fX1 + fDir * w * 0.10f; val cyp = fY1 + fR * 0.9f
            val exx = fX1 + fDir * w * 0.34f; val eyy = -fR * 1.6f
            val o = 1f - e2
            duckX = o * o * fX1 + 2f * o * e2 * cxp + e2 * e2 * exx
            duckY = o * o * fY1 + 2f * o * e2 * cyp + e2 * e2 * eyy
            duckS = fR * 0.56f * (1.50f - 0.55f * e2)
            duckRot = fDir * (-8f + 38f * e2) * 0.0174533f
            duckSq = -0.16f * e2
            duckBeak = 0.8f; duckHappy = 1f; duckBlink = 0f
            duckWing = 0.60f + 0.60f * sin(fT * 44f)
            duckRays = 0f; duckAlpha = 1f
            fEmit -= dt
            if (fEmit <= 0f) {
                fEmit = 0.028f
                hsv(rnd.nextFloat(), 0.35f, 1f)
                emit(K_STAR, duckX - fDir * duckS * 0.7f + (rnd.nextFloat() - 0.5f) * duckS, duckY + duckS * 0.5f + (rnd.nextFloat() - 0.5f) * duckS,
                    -fDir * 40f * dp, 70f * dp, (5f + 6f * rnd.nextFloat()) * dp, 0.5f + 0.4f * rnd.nextFloat(), hr, hg, hb, 1f, 160f * dp, 1.6f, 0f, rnd.nextFloat())
                emit(K_GLOW, duckX - fDir * duckS * 0.5f, duckY + duckS * 0.4f, 0f, 30f * dp, duckS * 0.45f, 0.35f, 1f, 0.95f, 0.70f, 0.30f, 0f, 0f, -duckS * 0.6f, 0f)
            }
            if (u >= 1f) { duck = DUCK_NONE; if (tNext <= 0f) tNext = 20f + 8f * rnd.nextFloat() }
        }
        // petits feux d'artifice autour, juste après l'éclatement
        if (fFire > 0) {
            fFireT -= dt
            if (fFireT <= 0f) {
                fFireT = 0.17f; fFire--
                val a = rnd.nextFloat() * 6.2832f
                starBurst(fX0 + cos(a) * fR * (1.2f + rnd.nextFloat()), fY0 + sin(a) * fR * (0.9f + 0.8f * rnd.nextFloat()) - fR * 0.3f, fR * 0.45f, 11)
            }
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
            p.treasure = b.kind == Bubble.KIND_TREASURE
            p.t = 0f; p.dur = if (p.treasure) 0.30f else if (b.giant) 0.24f else 0.17f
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
        val big = b.giant || b.kind == Bubble.KIND_TREASURE
        val n = if (light) 9 else if (b.kind == Bubble.KIND_TREASURE) 44 else if (b.giant) 34 else min(24, 12 + (r / dp / 7f).toInt())
        val g = 780f * dp
        for (k in 0 until n) {
            val a = (k + rnd.nextFloat() * 0.8f) / n * 6.2832f
            val ox = cos(a); val oy = sin(a)
            var dx = ox + awx * 0.55f; var dy = oy + awy * 0.55f
            val dl = max(0.2f, sqrt(dx * dx + dy * dy)); dx /= dl; dy /= dl
            val sp = max(150f * dp, r * (1.7f + 2.6f * rnd.nextFloat()))
            val size = (1.7f + 2.3f * rnd.nextFloat()) * dp * (if (big) 1.3f else 1f)
            if (big) hsv(k.toFloat() / n, 0.55f, 1f) else { hr = 0.72f + 0.28f * tr; hg = 0.72f + 0.28f * tg; hb = 0.72f + 0.28f * tb }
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
