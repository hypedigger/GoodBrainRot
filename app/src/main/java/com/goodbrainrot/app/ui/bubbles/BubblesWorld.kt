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
//
// Le « jackpot du canard » (comme la super étoile de la Pluie d'étoiles) : au dixième toucher la bulle surprise prend
// son élan (elle se contracte, blanchit, tremble, des étincelles convergent vers elle ; le reste du lagon ralentit et
// s'assombrit), puis éclate. Une onde irisée part d'elle et fait éclater, une à une, toutes les bulles de jeu à
// l'écran quand elle les atteint. Chaque point gagné devient une perle brillante (dorée pour le canard, à la couleur de
// la bulle sinon) qui file, une à une, jusqu'au score ; l'écran verse un point à chaque perle arrivée.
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
    /** Bulle surprise : contraction pendant l'élan du jackpot (1 = taille normale). */
    var squeeze = 1f
    /** Bulle de jeu promise à l'onde du jackpot : elle éclatera quand l'onde l'atteindra (on ne peut plus la toucher). */
    var doom = false
    /** Bulle de la mise en place (sans toucher l'écran) : elle attend à cette hauteur au lieu de monter ; < 0 d'ordinaire. */
    var homeY = -1f

    /**
     * Rayon affiché : la grosse bulle rapetisse un peu à chaque toucher et se déforme comme de la gelée ;
     * la bulle surprise, elle, gonfle à chaque toucher (on la sent se tendre).
     */
    fun drawR(): Float = if (kind == KIND_TREASURE) r * (1f + 0.022f * hits) * (1f + 0.20f * sq) * squeeze else r * (1f - 0.07f * hits) * (1f + 0.24f * sq)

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

/** Un visiteur du décor (poisson, oiseau, lanterne…) : dessiné dans le décor, donc vu aussi à travers les bulles. */
internal class Guest {
    var active = false
    var kind = 0
    var x = 0f; var y = 0f
    var s = 0f                       // demi-taille
    var vx = 0f; var vy = 0f
    var bob = 0f                     // amplitude du balancement (px)
    var t = 0f; var phase = 0f
    var hue = 0f
    var rot = 0f                     // radians, y vers le bas
    var alpha = 1f
    var delay = 0f
}

internal class BubblesWorld(val dp: Float) {
    companion object {
        // ---- émerveillement : des bulles éclatées à la suite embellissent le décor (voir [credit])
        const val WONDER_MAX = 5
        /** Bulles à éclater pour chaque palier (une grosse bulle compte pour 3, la bulle surprise pour 6). */
        val WONDER_AT = intArrayOf(5, 13, 24, 38, 55)
        /** Après le dernier palier : une petite parade de temps en temps, sans fin. */
        const val WONDER_AGAIN = 30
        const val MAX_GUESTS = 14
        const val G_FISH = 0; const val G_TURTLE = 1; const val G_BIRD = 2; const val G_BALLOON = 3; const val G_LANTERN = 4
        const val G_HEART = 5; const val G_COMET = 6; const val G_SAUCER = 7
        /** Décors de jeu, puis celui du fond du menu. */
        const val SCENES = 5; const val SCENE_MENU = 5
        /** Fenêtres du menu : les trois niveaux, puis une bulle par monde. */
        const val CARDS = 3 + SCENES
        /** Deux éclatements séparés de moins que cela s'enchaînent (s). */
        private const val RUN_GAP = 1.6f

        const val SLOTS = 7
        const val FAR = 14
        /** Bulles à la fois sur une moitié d'écran de téléphone. */
        const val HALF_SLOTS = 5
        const val SHOW = 5
        const val MAX_BUBBLES = SLOTS + FAR + SHOW
        const val MAX_POPS = 24
        const val MAX_PARTS = 1024
        /** Perles du jackpot : au plus 15 (canard) + 7 bulles × 5 points. */
        const val MAX_ORBS = 64
        const val MAX_AMB = 84

        const val MODE_MENU = 0; const val MODE_PLAY = 1; const val MODE_OVER = 2
        const val K_GLOW = 0f; const val K_DROP = 1f; const val K_RING = 2f; const val K_STAR = 3f
        /** Confetti : petit rectangle de papier qui tournoie en tombant. */
        const val K_CONF = 4f
        /** Perle du jackpot (petite sphère brillante avec halo et scintillement) ; onde irisée du jackpot. */
        const val K_GEM = 5f; const val K_WAVE = 6f

        /** Valeur (en points) d'une bulle ordinaire, d'une bulle à étoile et de la bulle surprise. */
        const val VALUE_NORMAL = 1; const val VALUE_GIANT = 5; const val VALUE_TREASURE = 15
        /** Élan du jackpot avant l'éclatement (calé sur la montée de l'arpège de la super étoile). */
        const val JP_ANT = 0.33f
        private const val JP_WAVE_S = 0.80f
        private const val ORB_FLIGHT = 0.55f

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
        /** Dixième toucher encaissé : la bulle surprise prend son élan avant d'éclater (jackpot). */
        const val T_WIND = 4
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
    /** Décor affiché en jeu : 0 lagon, 1 ciel du soir, 2 nuit polaire, 3 ciel de bonbons, 4 espace. */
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
    /** Fenêtres du menu (gauche, haut, droite, bas en px) × [CARDS] ; largeur nulle = inconnue. */
    val cards = FloatArray(CARDS * 4)
    /** Décor et embellissement montrés par chaque fenêtre. */
    val cardScene = IntArray(CARDS) { if (it < 3) it else it - 3 }
    val cardWonder = FloatArray(CARDS)
    /** Habillage des bulles : celui du décor en jeu, celui du monde choisi au menu. */
    var skin = 0; private set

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
    /** Poussières montrées : de plus en plus avec l'émerveillement. */
    val ambShown: Int get() = min(aN, (ambBase + (aN - ambBase) * wonder / WONDER_MAX).toInt())
    private var ambBase = 0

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
    /** Envol de fin de partie : il file sur le côté au lieu de monter (en haut, l'écran de fin affiche son titre). */
    private var fLow = false

    // ---- jackpot du canard (voir l'en-tête). Les compteurs « Seq » ne font que monter : l'écran les compare à ce qu'il a déjà vu.
    var jpOn = false; private set
    /** Secondes depuis le dixième toucher (rien n'avance en pause). */
    var jpT = 0f; private set
    var jpBurst = false; private set
    var jpOx = 0f; private set
    var jpOy = 0f; private set
    var jpR = 0f; private set
    /** Rayon courant de l'onde (< 0 : pas d'onde). */
    var jpWaveR = -1f; private set
    var jpWaveA = 0f; private set
    private var jpWaveV = 0f; private var jpMaxR = 0f
    /** Points promis (canard + bulles condamnées) et bulles condamnées, fixés au dixième toucher. */
    var jpPlanPts = 0; private set
    var jpPlanPops = 0; private set
    /** Pour le compteur du centre : points ramassés jusqu'ici et bulles éclatées par l'onde. */
    var jpValue = 0; private set
    var jpCount = 0; private set
    var jpPoppedSeq = 0; private set
    var jpLandedSeq = 0; private set
    var jpBurstSeq = 0; private set
    var jpFinaleSeq = 0; private set
    /** Les points voyagent en perles jusqu'au score (sinon : pas de perles, l'écran les verse d'un coup). Réglé par l'écran avant le toucher. */
    var orbsOk = false
    /** Centre du score à l'écran (px) ; x < 0 = inconnu. */
    var anchorX = -1f
    var anchorY = 0f
    /** Ralenti du lagon (1 = vitesse normale) et assombrissement du décor (0..1) pendant le jackpot. */
    var jpSlow = 1f; private set
    var jpDim = 0f; private set
    /** Ce jackpot-ci envoie ses points en perles (sinon l'écran les verse d'un coup). */
    var jpOrbs = false; private set
    private var jpLanded = 0
    private var jpFinaleT = -1f
    private var jpNext = 0f; private var jpGap = 0.05f
    private var jpEmit = 0f
    private var jpTapX = 0f; private var jpTapY = 0f
    // perles : départ (centre de la bulle éclatée), écart et angle autour de lui, instants d'apparition et d'envol, courbure
    val oOn = BooleanArray(MAX_ORBS)
    val oX = FloatArray(MAX_ORBS); val oY = FloatArray(MAX_ORBS); val oS = FloatArray(MAX_ORBS)
    val oR = FloatArray(MAX_ORBS); val oG = FloatArray(MAX_ORBS); val oB = FloatArray(MAX_ORBS); val oTw = FloatArray(MAX_ORBS)
    private val oX0 = FloatArray(MAX_ORBS); private val oY0 = FloatArray(MAX_ORBS)
    private val oA = FloatArray(MAX_ORBS); private val oD = FloatArray(MAX_ORBS); private val oSize = FloatArray(MAX_ORBS)
    private val oT0 = FloatArray(MAX_ORBS); private val oLaunch = FloatArray(MAX_ORBS); private val oBend = FloatArray(MAX_ORBS)
    private val oEmit = FloatArray(MAX_ORBS)

    // ---- émerveillement. Rien ne se perd jamais : un toucher à côté ou une pause ne font rien redescendre.
    private var wonderPts = 0
    private var wonderNext = WONDER_AT[0]
    /** Palier atteint, 0 à [WONDER_MAX]. */
    var wonderLevel = 0; private set
    /** Le même, en douceur (lu par les décors). */
    var wonder = 0f; private set
    /** Compte les paliers et les parades : l'écran le compare à ce qu'il a déjà vu (son, vibration). */
    var milestoneSeq = 0; private set
    /** Éclatements enchaînés (1 = tout seul). */
    var run = 0; private set
    private var runT = 0f
    val guests = Array(MAX_GUESTS) { Guest() }
    private var gNext = 6f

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
        if (placing) for (i in 0..1) placeAt(bubbles[i], i)
        initAmbient()
    }

    fun toMenu() {
        mode = MODE_MENU; placing = false
        urgent = false; veilUp = false
        trans = 1f; transCard = -1
        for (i in 0 until SLOTS) bubbles[i].active = false
        tState = T_OFF; tb.active = false; duck = DUCK_NONE; duckRays = 0f; fFire = 0
        jpReset()
        for (i in SLOTS + FAR until MAX_BUBBLES) { val b = bubbles[i]; if (!b.active || b.fade < 1f) spawnShow(b, scatter = true) }
        stageClear()
        wonderReset()
        initAmbient()
    }

    private fun wonderReset() {
        wonderPts = 0; wonderNext = WONDER_AT[0]; wonderLevel = 0; run = 0; runT = 0f
        gNext = 5f
        for (g in guests) g.active = false
    }

    /**
     * Une bulle vient d'éclater en (x, y) : le décor s'embellit. Enchaînées, les bulles sèment de plus en plus
     * d'étoiles ; à chaque palier le décor gagne quelque chose (voir uWon dans les shaders) et une parade passe.
     */
    private fun credit(x: Float, y: Float, r: Float, worth: Int) {
        run = if (runT > 0f) run + 1 else 1
        runT = RUN_GAP
        if (run >= 3) {
            val n = min(9, run - 1)
            for (k in 0 until n) {
                val a = (k + rnd.nextFloat()) / n * 6.2832f
                val sp = max(90f * dp, r * (1.1f + 1.3f * rnd.nextFloat()))
                hsv(run * 0.09f + k * 0.05f, 0.42f, 1f)
                emit(K_STAR, x + cos(a) * r * 0.5f, y + sin(a) * r * 0.5f, cos(a) * sp, sin(a) * sp - 60f * dp,
                    (5f + 6f * rnd.nextFloat()) * dp, 0.55f + 0.4f * rnd.nextFloat(), hr, hg, hb, 1f, 240f * dp, 2f, 0f, rnd.nextFloat())
            }
            hsv(run * 0.09f, 0.45f, 1f)
            emit(K_RING, x, y, 0f, 0f, r * 0.6f, 0.45f, hr, hg, hb, 0.55f, 0f, 0f, r * (2.2f + 0.2f * n), 0.07f)
        }
        wonderPts += worth
        while (wonderPts >= wonderNext) {
            if (wonderLevel < WONDER_MAX) wonderLevel++
            wonderNext = if (wonderLevel < WONDER_MAX) WONDER_AT[wonderLevel] else wonderNext + WONDER_AGAIN
            milestone()
        }
    }

    /** Un palier : une vague d'étoiles monte du bas du décor, et la parade du monde passe. */
    private fun milestone() {
        milestoneSeq++
        flash = max(flash, 0.28f)
        for (k in 0 until 26) {
            hsv(k / 26f, 0.40f, 1f)
            emit(K_STAR, w * (k + rnd.nextFloat()) / 26f, h + 10f * dp, (rnd.nextFloat() - 0.5f) * 40f * dp, -h * (0.45f + 0.55f * rnd.nextFloat()),
                (7f + 8f * rnd.nextFloat()) * dp, 1.1f + 0.7f * rnd.nextFloat(), hr, hg, hb, 1f, h * 0.16f, 0.5f, 0f, rnd.nextFloat())
        }
        parade()
    }

    private fun guest(): Guest? { for (g in guests) if (!g.active) return g; return null }

    /** Fait entrer un visiteur ; [dir] : sens de la traversée ; [y] : hauteur (0 en haut, 1 en bas) ; [k] : place dans le groupe. */
    private fun enter(kind: Int, dir: Float, y: Float, sizeDp: Float, hue: Float, delay: Float, speedK: Float = 1f): Guest? {
        val g = guest() ?: return null
        val unit = min(dp, min(w, h) / 360f)
        g.active = true; g.kind = kind; g.t = 0f; g.phase = rnd.nextFloat() * 6.28f
        g.hue = hue; g.alpha = 1f; g.delay = delay; g.s = sizeDp * unit; g.rot = 0f
        if (kind == G_BALLOON || kind == G_LANTERN || kind == G_HEART) {
            // ceux-là montent, en se balançant
            g.x = w * y; g.y = h + g.s * 1.2f
            g.vx = (rnd.nextFloat() - 0.5f) * 10f * dp; g.vy = -h / 11f * speedK
            g.bob = 10f * unit
        } else if (kind == G_COMET) {
            // elle file en travers du ciel, un peu vers le bas
            g.x = if (dir > 0f) -g.s * 1.2f else w + g.s * 1.2f; g.y = h * y
            g.vx = dir * max(w, h * 0.6f) / 1.9f * speedK; g.vy = kotlin.math.abs(g.vx) * 0.42f
            g.rot = dir * 0.398f; g.bob = 0f
        } else {
            g.x = if (dir > 0f) -g.s * 1.2f else w + g.s * 1.2f; g.y = h * y
            g.vx = dir * (max(w, 300f * dp) / 6.5f) * speedK; g.vy = 0f
            g.bob = 7f * unit
        }
        return g
    }

    /** La parade du monde, à chaque palier (une autre chaque fois). */
    private fun parade() {
        val dir = if (rnd.nextBoolean()) 1f else -1f
        val y = 0.26f + 0.30f * rnd.nextFloat()
        val big = wonderLevel % 2 == 0
        when (scene) {
            0 -> {
                if (big) enter(G_TURTLE, dir, y + 0.10f, 62f, 0.4f, 0f, 0.62f)
                for (k in 0 until 7) enter(G_FISH, dir, y + 0.035f * ((k + 1) / 2) * (if (k % 2 == 0) 1f else -1f), 26f + 6f * rnd.nextFloat(),
                    wonderLevel * 0.17f + 0.04f * k, 0.30f * ((k + 1) / 2) + 0.1f * rnd.nextFloat())
            }
            1 -> if (big) for (k in 0 until 4) enter(G_BALLOON, dir, 0.14f + 0.24f * k, 44f + 16f * rnd.nextFloat(), 0.08f + 0.21f * k, 0.7f * ((k * 2) % 3), 0.9f + 0.2f * rnd.nextFloat())
                else for (k in 0 until 7) enter(G_BIRD, dir, y - 0.06f + 0.030f * ((k + 1) / 2) * (if (k % 2 == 0) 1f else -1f), 22f, 0f, 0.32f * ((k + 1) / 2), 0.95f)
            3 -> if (big) for (k in 0 until 4) enter(G_BALLOON, dir, 0.14f + 0.24f * k, 42f + 14f * rnd.nextFloat(), 0.92f + 0.17f * k, 0.7f * ((k * 2) % 3), 0.9f + 0.2f * rnd.nextFloat())
                else for (k in 0 until 9) enter(G_HEART, dir, 0.07f + 0.105f * k + 0.03f * rnd.nextFloat(), 27f + 12f * rnd.nextFloat(), k * 0.13f, 1.8f * rnd.nextFloat(), 1f + 0.5f * rnd.nextFloat())
            4 -> {
                if (big) enter(G_SAUCER, dir, y, 46f, 0.45f, 0.9f, 0.70f)
                for (k in 0 until 6) enter(G_COMET, dir, -0.10f + 0.10f * k, 74f + 26f * rnd.nextFloat(), k * 0.17f, 0.42f * k + 0.2f * rnd.nextFloat(), 0.9f + 0.3f * rnd.nextFloat())
            }
            else -> for (k in 0 until 9) enter(G_LANTERN, dir, 0.07f + 0.105f * k + 0.04f * rnd.nextFloat(), 20f + 13f * rnd.nextFloat(), 0.06f, 2.2f * rnd.nextFloat(), 0.8f + 0.5f * rnd.nextFloat())
        }
    }

    /** Entre deux paliers, un visiteur isolé passe de temps en temps, de plus en plus souvent. */
    private fun lone() {
        val dir = if (rnd.nextBoolean()) 1f else -1f
        val y = 0.18f + 0.50f * rnd.nextFloat()
        when (scene) {
            0 -> { val hue = rnd.nextFloat(); for (k in 0 until 2) enter(G_FISH, dir, y + 0.03f * k, 17f + 9f * rnd.nextFloat(), hue, 0.4f * k, 0.8f) }
            1 -> if (rnd.nextFloat() < 0.4f) enter(G_BALLOON, dir, 0.12f + 0.76f * rnd.nextFloat(), 34f + 12f * rnd.nextFloat(), rnd.nextFloat(), 0f, 0.8f)
                else for (k in 0 until 3) enter(G_BIRD, dir, y * 0.8f + 0.02f * k, 17f, 0f, 0.3f * k, 0.9f)
            3 -> for (k in 0 until 2) enter(G_HEART, dir, 0.1f + 0.8f * rnd.nextFloat(), 22f + 10f * rnd.nextFloat(), rnd.nextFloat(), 0.7f * k, 0.9f)
            4 -> if (rnd.nextFloat() < 0.3f) enter(G_SAUCER, dir, y * 0.8f, 30f, 0.45f, 0f, 0.6f)
                else enter(G_COMET, dir, 0.35f * rnd.nextFloat(), 66f, rnd.nextFloat(), 0f)
            else -> for (k in 0 until 2) enter(G_LANTERN, dir, 0.1f + 0.8f * rnd.nextFloat(), 17f + 10f * rnd.nextFloat(), 0.06f, 0.8f * k, 0.8f)
        }
    }

    private fun updateWonder(dt: Float) {
        wonder += (wonderLevel - wonder) * min(1f, dt * 1.1f)
        runT = max(0f, runT - dt)
        if (wonderLevel > 0 && mode != MODE_MENU) {
            gNext -= dt
            if (gNext <= 0f) { gNext = 9.5f - 1.1f * wonderLevel + 3f * rnd.nextFloat(); lone() }
        }
        for (g in guests) {
            if (!g.active) continue
            if (g.delay > 0f) { g.delay -= dt; continue }
            g.t += dt
            g.x += g.vx * dt; g.y += g.vy * dt
            val m = g.s * 1.3f
            if (g.vy < 0f) { if (g.y < -m) g.active = false } else if ((g.vx > 0f && g.x > w + m) || (g.vx < 0f && g.x < -m)) g.active = false
        }
    }

    /** Au menu : le monde que montrent les trois cartes ([sc] < 0 : un par niveau), de plus en plus beau d'une carte à l'autre. */
    fun showWorld(sc: Int) {
        for (i in 0 until 3) { cardScene[i] = if (sc < 0) i else sc; cardWonder[i] = if (sc < 0) 0f else i * 2f }
        skin = max(0, sc)
        menuFade = 0.25f * menuFade
    }

    /** Voile de lumière (0..1) qui cache le passage d'un écran à l'autre (à deux) ; il se lève tout seul. */
    var veil = 0f; private set
    private var veilUp = false
    fun veilOn() { veilUp = true }

    /** Un côté d'une partie à deux : moins de bulles à la fois, une bulle surprise plus petite, et un voile qui se lève. */
    var half = false; private set
    private var slots = SLOTS
    fun startHalf(level: Int, speedFactor: Float, sc: Int) {
        half = true
        slots = if (min(w, h) > 520f * dp) SLOTS else HALF_SLOTS
        startGame(level, speedFactor, sc)
        veil = 1f; veilUp = false
        tNext = 4f + 4f * rnd.nextFloat()
    }

    /** Fin d'une partie à deux : ce monde-ci prend tout l'écran, aussi beau que le plus beau des deux côtés. */
    fun openEnd(sc: Int, reached: Int) {
        for (b in bubbles) if (b.kind != Bubble.KIND_FAR) b.active = false
        tState = T_OFF; tb.active = false; duck = DUCK_NONE; duckRays = 0f
        jpReset(); stageClear(); wonderReset()
        scene = sc.coerceIn(0, SCENES - 1); skin = 0      // bulles nues : on y lit des chiffres
        wonderLevel = reached.coerceIn(0, WONDER_MAX); wonder = wonderLevel.toFloat(); gNext = 2f
        mode = MODE_OVER; urgent = false
        trans = 1f; transCard = -1
        veil = 1f; veilUp = false
        initAmbient()
    }

    /** Partie sans toucher l'écran : des bulles plus grosses (on joue à deux pas), plus souvent sur les côtés, là où vont les mains. */
    @Volatile var hands = false
    /** Mise en place : deux bulles attendent, une de chaque côté ; éclatées toutes les deux, [placed] devient vrai. */
    var placing = false; private set
    val placed: Boolean get() = placing && !bubbles[0].active && !bubbles[1].active
    fun startPlacing(level: Int, sc: Int) {
        startGame(level, 1f, sc); placing = true; tNext = 1e9f
        for (i in 0 until SLOTS) bubbles[i].active = false
        for (i in 0..1) { val b = bubbles[i]; b.active = true; b.delayMs = 0f; spawnGame(b); b.giant = false; b.hue = 0.1f + 0.45f * i; placeAt(b, i) }
    }
    private fun placeAt(b: Bubble, i: Int) {
        b.r = min(w, h) * (if (w > h) 0.155f else 0.135f); b.baseX = w * (0.5f + (if (i == 0) -1f else 1f) * (if (w > h) 0.225f else 0.31f)); b.homeY = h * (if (w > h) 0.36f else 0.36f); b.durMs = 1e9f; b.swayAmp = 5f * dp
    }

    /** Lance une partie : [level] 0-2, [speedFactor] est la vitesse du niveau (inchangée), [sc] le décor. */
    fun startGame(level: Int, speedFactor: Float, sc: Int = level) {
        scene = sc.coerceIn(0, SCENES - 1); skin = scene
        speed = speedFactor
        transCard = if (mode == MODE_MENU && cardKnown(level)) level else -1
        trans = if (transCard >= 0) 0f else 1f
        mode = MODE_PLAY; placing = false
        urgent = false; celebrateLeft = 0
        stageClear()
        // la première bulle surprise arrive tôt, à chaque partie : même une partie de 10 s la voit passer
        tState = T_OFF; tb.active = false; duck = DUCK_NONE; duckRays = 0f; fFire = 0
        jpReset()
        wonderReset()
        tNext = 3.2f
        for (i in 0 until SLOTS) {
            val b = bubbles[i]
            b.active = i < slots; b.delayMs = i * 350f; b.progress = 0f; b.r = 0f; b.fade = 1f
            if (b.active && b.delayMs <= 0f) spawnGame(b)
        }
        initAmbient()
    }

    /** Fin de partie : les bulles encore à l'écran éclatent toutes seules (ni son ni points). */
    fun finish() {
        if (mode != MODE_PLAY) return
        mode = MODE_OVER
        urgent = false
        jpReset()   // (les points encore en route sont versés d'un coup par l'écran)
        for (i in 0 until SLOTS) {
            val b = bubbles[i]
            if (b.active && b.r > 0f && b.y > -b.r && b.y < h + b.r) burst(b, b.x, b.y - b.r * 0.4f, light = true)
            b.active = false
        }
        // la bulle surprise éclate elle aussi, et son canard s'envole sans attendre ; un canard déjà libéré repart de là où il est
        if (tState != T_OFF) {
            burst(tb, tb.x, tb.y - tb.r * 0.4f, light = true)
            tState = T_OFF; tb.active = false
            startFly(tb.x, tb.y, tb.r, if (tb.x < w * 0.5f) 1f else -1f)
            fLow = true
        } else if (duck == DUCK_PARTY || duck == DUCK_FLY) {
            startFly(duckX, duckY, fR, if (duckX < w * 0.5f) 1f else -1f)
            fLow = true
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
    private var sdMode = 0; private var sdX = 0f; private var sdY = 0f; private var sdS = 0f; private var sdCeil = -1f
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

    /**
     * Le canard de l'écran de fin ([mode] 1 = il danse, 2 = il encourage) autour du point (x, y), demi-taille [s].
     * [ceil] : bas du titre (px, < 0 = inconnu) ; le canard qui danse ne monte jamais au-dessus (il passerait dessous).
     */
    fun stageDuck(mode: Int, x: Float, y: Float, s: Float, ceil: Float = -1f) { sdMode = mode; sdX = x; sdY = y; sdS = s; sdCeil = ceil }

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
            // record : il jaillit de derrière la bulle (il ne tombe plus du ciel : il passait sous le titre) et danse dessus
            // en semant des étoiles
            val hop = kotlin.math.abs(sin(sdT * 5.4f))
            // (sous le titre : le haut de sa tête est à ~1,05 s au-dessus de son centre ; s'il manque de place il saute
            // moins haut, voire se pose un peu plus bas sur la bulle)
            val y0 = if (sdCeil > 0f) max(sdY, sdCeil + 1.05f * s) else sdY
            val hopAmp = if (sdCeil > 0f) ((y0 - sdCeil) / s - 1.05f).coerceIn(0f, 0.60f) else 0.60f
            duckX = sdX + sin(sdT * 2.7f) * s * 0.30f
            duckS = s * (1f + 0.05f * sin(sdT * 10.8f)) * (0.25f + 0.75f * ae)
            duckY = y0 - hop * s * hopAmp * arrive + (1f - ae) * s * 1.6f
            if (sdCeil > 0f) duckY = max(duckY, sdCeil + 1.05f * duckS)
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
            if (!b.active || b.r <= 0f || b.delayMs > 0f || b.doom) continue
            val dx = tx - b.x; val dy = ty - b.y
            val d = sqrt(dx * dx + dy * dy)
            val br = b.drawR()
            if (d <= br * 1.15f + 8f * dp) {
                val nd = d / br
                if (nd < bestD) { bestD = nd; best = b }
            }
        }
        // la bulle surprise : même règle (la plus proche du doigt, en proportion de son rayon)
        if (tState != T_OFF && tState != T_WIND && tb.active) {
            val dx = tx - tb.x; val dy = ty - tb.y
            val d = sqrt(dx * dx + dy * dy)
            val br = tb.drawR()
            if (d <= br * 1.15f + 8f * dp && d / br < bestD) {
                if (tb.hits < TREASURE_HITS - 1) { hitTreasure(tx, ty); lastHits = tb.hits; return HIT_TREASURE_TAP }
                startJackpot(tx, ty)
                credit(tb.x, tb.y, tb.r * 0.6f, 6)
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
        if (placing) { burst(b, tx, ty, light = false); starBurst(b.x, b.y, b.r, 10); b.active = false; return HIT_NORMAL }
        burst(b, tx, ty, light = false)
        credit(b.x, b.y, b.drawR(), if (giant) 3 else 1)
        spawnGame(b)   // la bulle suivante repart aussitôt du bas, comme avant
        return if (giant) HIT_GIANT else HIT_NORMAL
    }

    /** Une main passe ici, sans toucher l'écran : une poussière d'étoile s'en détache. */
    fun dust(x: Float, y: Float) {
        if (mode != MODE_PLAY || paused) return
        val a = rnd.nextFloat() * 6.2832f; val sp = (18f + 42f * rnd.nextFloat()) * dp
        emit(K_STAR, x, y, cos(a) * sp, sin(a) * sp - 14f * dp, (3.5f + 5.5f * rnd.nextFloat()) * dp, 0.5f + 0.5f * rnd.nextFloat(), 1f, 0.90f, 0.62f, 1f, 70f * dp, 1.4f, 0f, rnd.nextFloat())
    }

    // ------------------------------------------------------------------ avance

    fun update(dtRaw: Float) {
        if (w == 0f) return
        val dt = if (paused) 0f else dtRaw
        time += dt
        if (time > 7200f) time -= 7200f
        flash = max(0f, flash - dt * 3.2f)
        veil = if (veilUp) min(1f, veil + dt / 0.22f) else max(0f, veil - dt / 0.55f)
        urgentAmt += ((if (urgent && mode == MODE_PLAY) 1f else 0f) - urgentAmt) * min(1f, dt * 8f)
        dim += ((if (mode == MODE_OVER) 0.72f else 0f) - dim) * min(1f, dt * 4f)
        if (trans < 1f) trans = min(1f, trans + dt / 0.5f)
        val wantMenu = mode == MODE_MENU && cardKnown(0)
        menuFade = if (wantMenu) min(1f, menuFade + dt / 0.35f) else if (mode == MODE_MENU) 0f else menuFade

        val dtMs = dt * 1000f
        val dtS = dt * jpSlow                      // le lagon ralentit pendant l'élan du jackpot
        for (i in 0 until MAX_BUBBLES) {
            val b = bubbles[i]
            if (!b.active) continue
            if (b.delayMs > 0f) {
                b.delayMs -= dtMs
                if (b.delayMs <= 0f) { b.delayMs = 0f; spawnGame(b) }
                continue
            }
            b.age += dtS
            b.progress += dtS * 1000f / b.durMs
            // (une bulle condamnée par l'onde qui sortirait de l'écran avant d'être atteinte éclate tout de suite : ses points sont promis)
            if (b.doom && b.progress >= 1f) { jpChainPop(b); continue }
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
            if (b.homeY >= 0f) { val e = 1f - min(1f, b.age / 1.1f); b.y = b.homeY + (h + b.r - b.homeY) * e * e * e + sin(b.age * 1.7f + b.swayPhase) * 6f * dp + b.ky }
        }

        updateTreasure(dt)
        updateJackpot(dt)
        updateStage(dt)
        updateWonder(dt)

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
            ax[k] += (avx[k] + sin(time * 0.6f + aPhase[k] * 6.28f) * 5f * dp) * dtS
            ay[k] += avy[k] * dtS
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
        b.homeY = -1f
        b.r = sizeDp * dp * 0.5f * (if (!hands) 1f else (min(w, h) / (380f * dp)).coerceIn(1f, 1.9f) * (if (b.giant) 1f else 1.25f))
        var at = rnd.nextFloat(); if (hands && at > 0.36f && at < 0.64f && rnd.nextFloat() < 0.6f) at = if (rnd.nextBoolean()) at - 0.34f else at + 0.34f
        b.baseX = b.r + max(0f, w - 2f * b.r) * at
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
        b.hits = 0; b.sq = 0f; b.sqv = 0f; b.glint = 0f; b.doom = false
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
    private fun treasureR(): Float = min(112f * dp, min(w, h) * (if (half) 0.24f else 0.30f))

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
        b.hits = 0; b.sq = 0f; b.sqv = 0f; b.glint = 0f; b.squeeze = 1f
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
        fDir = dir; fLow = false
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
                T_WIND -> {}                                   // (l'élan est mené par updateJackpot)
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
            if (tState == T_WIND) {
                // l'élan : elle tremble de plus en plus fort
                val u = min(1f, jpT / JP_ANT)
                b.x += sin(jpT * 190f) * b.r * 0.035f * u; b.y += cos(jpT * 163f) * b.r * 0.035f * u
            }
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
            val exx = if (fLow) (if (fDir > 0f) w + fR * 1.8f else -fR * 1.8f) else fX1 + fDir * w * 0.34f
            val eyy = if (fLow) fY1 - h * 0.10f else -fR * 1.6f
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

    // ------------------------------------------------------------------ jackpot du canard

    private fun jpReset() {
        jpOn = false; jpBurst = false; jpWaveR = -1f; jpFinaleT = -1f; jpOrbs = false
        for (i in 0 until SLOTS) bubbles[i].doom = false
        for (i in 0 until MAX_ORBS) oOn[i] = false
        tb.squeeze = 1f
    }

    /**
     * Dixième toucher : tout le jackpot est décidé ici (bulles condamnées, points promis), puis la bulle prend son élan
     * pendant [JP_ANT] s avant d'éclater. Une bulle est condamnée si on la voit à l'écran ; on ne peut plus la toucher.
     */
    private fun startJackpot(tx: Float, ty: Float) {
        val b = tb
        b.hits = TREASURE_HITS
        tSegPulse = 1f; b.glint = 0.6f
        tState = T_WIND
        jpReset()
        jpOn = true; jpT = 0f; jpEmit = 0f
        jpOx = b.x; jpOy = b.y; jpR = b.drawR()
        jpTapX = tx - b.x; jpTapY = ty - b.y
        jpOrbs = orbsOk && anchorX >= 0f
        jpPlanPts = VALUE_TREASURE; jpPlanPops = 0
        jpValue = 0; jpCount = 0; jpLanded = 0
        for (i in 0 until SLOTS) {
            val o = bubbles[i]
            if (!o.active || o.r <= 0f || o.delayMs > 0f) continue
            val r = o.drawR()
            if (o.y - r * 0.6f > h || o.y + r * 0.6f < 0f) continue
            o.doom = true
            jpPlanPops++
            jpPlanPts += if (o.giant) VALUE_GIANT else VALUE_NORMAL
        }
        // une perle par point, qui partent une à une (plus elles sont nombreuses, plus elles se suivent de près)
        jpGap = (1.15f / jpPlanPts).coerceIn(0.028f, 0.065f)
        jpNext = 0f
        // le canard s'emballe dans sa bulle
        dSpin = (if (rnd.nextBoolean()) 1f else -1f) * 720f; dSqV += 10f; duckBeak = 1f; duckHappy = 1f; dFlapKick = 1f
    }

    private fun smooth(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
    private fun easeOut3(x: Float): Float { val u = 1f - x.coerceIn(0f, 1f); return 1f - u * u * u }

    private fun updateJackpot(dt: Float) {
        if (!jpOn) {
            jpSlow += (1f - jpSlow) * min(1f, dt * 4f)
            jpDim = max(0f, jpDim - dt * 1.5f)
            return
        }
        jpT += dt
        if (!jpBurst) {
            // ---- l'élan : la bulle se contracte, blanchit et tremble ; des étincelles convergent vers elle ; le lagon ralentit
            val u = min(1f, jpT / JP_ANT)
            jpSlow = 1f - 0.88f * smooth(jpT / 0.10f)
            jpDim = smooth(u * 1.4f)
            val b = tb
            b.squeeze = if (u < 0.40f) 1f - 0.15f * easeOut3(u / 0.40f) else 0.85f + 0.30f * ((u - 0.40f) / 0.60f) * ((u - 0.40f) / 0.60f)
            b.glint = 0.5f + 0.75f * u
            b.wob = 0.03f + 0.07f * u
            tSegPulse = max(tSegPulse, 0.6f + 0.4f * sin(jpT * 40f))
            jpEmit -= dt
            while (jpEmit <= 0f) {
                jpEmit += 0.014f
                val a = rnd.nextFloat() * 6.2832f
                val d0 = b.r * (1.5f + 0.8f * rnd.nextFloat())
                val life = 0.20f + 0.10f * rnd.nextFloat()
                hsv(rnd.nextFloat(), 0.40f, 1f)
                emit(K_STAR, b.x + cos(a) * d0, b.y + sin(a) * d0, -cos(a) * d0 * 0.85f / life, -sin(a) * d0 * 0.85f / life,
                    (5f + 5f * rnd.nextFloat()) * dp, life, hr, hg, hb, 1f, 0f, 0f, -8f * dp, rnd.nextFloat())
            }
            if (jpT >= JP_ANT) jpExplode()
            return
        }
        val s = jpT - JP_ANT
        jpSlow = 0.12f + 0.88f * smooth(s / 0.6f)
        jpDim = 1f - smooth((s - 0.5f) / 1.4f)
        // ---- l'onde irisée : chaque bulle condamnée éclate quand elle l'atteint
        if (jpWaveR >= 0f) {
            jpWaveR = jpR * 0.6f + jpWaveV * s
            jpWaveA = 1f - smooth((jpWaveR / jpMaxR - 0.55f) / 0.5f)
            if (jpWaveR > jpMaxR * 1.08f) jpWaveR = -1f
        }
        var left = 0
        for (i in 0 until SLOTS) {
            val o = bubbles[i]
            if (!o.doom) continue
            val dx = o.x - jpOx; val dy = o.y - jpOy
            if (sqrt(dx * dx + dy * dy) - o.drawR() * 0.6f <= jpWaveR || s > JP_WAVE_S + 0.15f) jpChainPop(o) else left++
        }
        // ---- les perles : elles s'écartent, flottent un instant, puis filent une à une vers le score
        if (jpOrbs) for (i in 0 until MAX_ORBS) {
            if (!oOn[i]) continue
            if (orbPos(i, s)) { jpLand(i); continue }
            if (s > oLaunch[i]) {
                oEmit[i] -= dt
                if (oEmit[i] <= 0f) {
                    oEmit[i] = 0.04f
                    emit(K_STAR, oX[i] + (rnd.nextFloat() - 0.5f) * 6f * dp, oY[i] + (rnd.nextFloat() - 0.5f) * 6f * dp,
                        (rnd.nextFloat() - 0.5f) * 40f * dp, (rnd.nextFloat() - 0.5f) * 40f * dp, (3.5f + 3f * rnd.nextFloat()) * dp, 0.30f,
                        0.55f + 0.45f * oR[i], 0.55f + 0.45f * oG[i], 0.55f + 0.45f * oB[i], 0.9f, 0f, 2f, 0f, rnd.nextFloat())
                }
            }
        }
        // ---- toutes les perles sont arrivées : grand final sur le score
        if (jpFinaleT < 0f && left == 0 && (!jpOrbs || jpLanded >= jpPlanPts)) {
            jpFinaleT = s
            if (jpOrbs) jpFinale()
        }
        if (jpFinaleT >= 0f && s > jpFinaleT + 0.5f && jpWaveR < 0f) { jpOn = false; jpBurst = false }
    }

    /** Fin de l'élan : la bulle surprise éclate (fête du canard inchangée), l'onde part, et les quinze perles dorées du canard. */
    private fun jpExplode() {
        jpBurst = true
        jpBurstSeq++
        tb.squeeze = 1.15f
        burstTreasure(tb.x + jpTapX, tb.y + jpTapY)
        tb.squeeze = 1f
        jpOx = lastX; jpOy = lastY
        val c0 = sqrt(jpOx * jpOx + jpOy * jpOy); val c1 = sqrt((w - jpOx) * (w - jpOx) + jpOy * jpOy)
        val c2 = sqrt(jpOx * jpOx + (h - jpOy) * (h - jpOy)); val c3 = sqrt((w - jpOx) * (w - jpOx) + (h - jpOy) * (h - jpOy))
        jpMaxR = max(max(c0, c1), max(c2, c3))
        jpWaveV = (jpMaxR - jpR * 0.6f) / JP_WAVE_S
        jpWaveR = jpR * 0.6f; jpWaveA = 1f
        jpValue = VALUE_TREASURE
        // gerbe d'éclats irisés du film (gouttes arc-en-ciel lancées loin) en plus de la fête habituelle
        for (k in 0 until 36) {
            val a = (k + rnd.nextFloat()) / 36f * 6.2832f
            val sp = jpR * (2.6f + 2.4f * rnd.nextFloat())
            hsv(k / 36f, 0.55f, 1f)
            emit(K_DROP, jpOx + cos(a) * jpR, jpOy + sin(a) * jpR, cos(a) * sp, sin(a) * sp - 80f * dp,
                (2.4f + 2.4f * rnd.nextFloat()) * dp, 0.55f + 0.40f * rnd.nextFloat(), hr, hg, hb, 1f, 700f * dp, 1.6f, 0f, 0f)
        }
        if (jpOrbs) spawnOrbs(jpOx, jpOy, jpR, VALUE_TREASURE, -1f, 0f)
    }

    /** L'onde atteint une bulle condamnée : elle éclate (avec un éclair de sa couleur) et laisse ses perles. */
    private fun jpChainPop(b: Bubble) {
        b.doom = false
        val v = if (b.giant) VALUE_GIANT else VALUE_NORMAL
        val r = b.drawR()
        var ux = b.x - jpOx; var uy = b.y - jpOy
        val ul = sqrt(ux * ux + uy * uy)
        if (ul > 1f) { ux /= ul; uy /= ul } else { ux = 0f; uy = -1f }
        burst(b, b.x - ux * r * 0.7f, b.y - uy * r * 0.7f, light = false)
        tint(b.hue)
        emit(K_GLOW, b.x, b.y, 0f, 0f, r * 1.7f, 0.30f, hr, hg, hb, 0.55f, 0f, 0f, r * 1.2f, 0f)
        emit(K_RING, b.x, b.y, 0f, 0f, r * 0.6f, 0.42f, hr, hg, hb, 0.75f, 0f, 0f, r * 4.2f, 0.10f)
        for (k in 0 until 5) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = (90f + 120f * rnd.nextFloat()) * dp
            emit(K_STAR, b.x + cos(a) * r * 0.5f, b.y + sin(a) * r * 0.5f, cos(a) * sp, sin(a) * sp - 40f * dp,
                (6f + 5f * rnd.nextFloat()) * dp, 0.5f + 0.3f * rnd.nextFloat(), 0.6f + 0.4f * hr, 0.6f + 0.4f * hg, 0.6f + 0.4f * hb, 1f, 200f * dp, 2f, 0f, rnd.nextFloat())
        }
        jpPoppedSeq++; jpCount++; jpValue += v
        credit(b.x, b.y, r, 1)
        if (jpOrbs) spawnOrbs(b.x, b.y, r, v, b.hue, if (b.giant) 1f else 0f)
        // le lagon se vide un instant, puis les bulles reviennent du bas, l'une après l'autre
        b.r = 0f
        b.delayMs = 1200f + 380f * jpCount + 300f * rnd.nextFloat()
    }

    /** [n] perles autour de (x, y) ; [hue] < 0 : dorées (canard) ; [rainbow] : une couleur par perle (bulle à étoile). */
    private fun spawnOrbs(x: Float, y: Float, r: Float, n: Int, hue: Float, rainbow: Float) {
        val s = jpT - JP_ANT
        val a0 = rnd.nextFloat() * 6.2832f
        for (j in 0 until n) {
            var i = -1
            for (k in 0 until MAX_ORBS) if (!oOn[k]) { i = k; break }
            if (i < 0) { jpLanded++; jpLandedSeq++; continue }   // (n'arrive pas : la réserve couvre le pire cas)
            oOn[i] = true
            oX0[i] = x; oY0[i] = y
            oA[i] = a0 + j * 6.2832f / n + (rnd.nextFloat() - 0.5f) * 0.4f
            oD[i] = if (n == 1) r * 0.15f else if (hue < 0f) r * (0.80f + 0.45f * rnd.nextFloat()) else r * (0.35f + 0.35f * rnd.nextFloat())
            oT0[i] = s
            oLaunch[i] = max(s + 0.22f + j * 0.015f, jpNext); jpNext = oLaunch[i] + jpGap
            oBend[i] = (rnd.nextFloat() - 0.5f) * 1.1f
            oSize[i] = (if (hue < 0f) 27f else 24f) * dp
            oTw[i] = rnd.nextFloat()
            oEmit[i] = 0f
            when {
                hue < 0f -> { hr = 1f; hg = 0.80f; hb = 0.30f }
                rainbow > 0.5f -> hsv(j.toFloat() / n + rnd.nextFloat() * 0.1f, 0.62f, 1f)
                else -> hsv(hue, 0.62f, 1f)
            }
            oR[i] = hr; oG[i] = hg; oB[i] = hb
            oX[i] = x; oY[i] = y; oS[i] = 0f
        }
    }

    /** Place la perle [i] à l'instant [s] (depuis l'éclatement) ; renvoie vrai quand elle est arrivée au score. */
    private fun orbPos(i: Int, s: Float): Boolean {
        val e0 = easeOut3((s - oT0[i]) / 0.28f)
        val p0x = oX0[i] + cos(oA[i]) * oD[i] * e0
        val p0y = oY0[i] + sin(oA[i]) * oD[i] * e0 + sin(s * 6f + i) * 3f * dp
        val grow = easeOut3((s - oT0[i]) / 0.18f)
        val u = (s - oLaunch[i]) / ORB_FLIGHT
        if (u <= 0f) {
            oX[i] = p0x; oY[i] = p0y
            oS[i] = oSize[i] * (grow * (1f + 0.25f * sin(min(1f, (s - oT0[i]) / 0.18f) * 3.1416f)) + 0.06f * sin(s * 9f + i * 1.7f))
            return false
        }
        if (u >= 1f) return true
        val k = u * u * (0.6f + 0.4f * u)                        // elle démarre doucement puis file
        val ax = anchorX; val ay = anchorY
        val dx = ax - p0x; val dy = ay - p0y
        val qx = p0x + dx * 0.45f - dy * oBend[i] * 0.45f; val qy = p0y + dy * 0.45f + dx * oBend[i] * 0.45f
        val o = 1f - k
        oX[i] = o * o * p0x + 2f * o * k * qx + k * k * ax
        oY[i] = o * o * p0y + 2f * o * k * qy + k * k * ay
        oS[i] = oSize[i] * (1f - 0.30f * k)
        return false
    }

    /** Une perle touche le score : petit éclat doré, le score « encaisse » (l'écran verse le point). */
    private fun jpLand(i: Int) {
        oOn[i] = false
        jpLanded++; jpLandedSeq++
        val x = anchorX; val y = anchorY
        emit(K_RING, x, y, 0f, 0f, 10f * dp, 0.28f, 0.6f + 0.4f * oR[i], 0.6f + 0.4f * oG[i], 0.6f + 0.4f * oB[i], 0.7f, 0f, 0f, 150f * dp, 0.12f)
        emit(K_GLOW, x, y, 0f, 0f, 26f * dp, 0.20f, oR[i], oG[i], oB[i], 0.45f, 0f, 0f, 20f * dp, 0f)
        for (k in 0 until 3) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = (70f + 110f * rnd.nextFloat()) * dp
            emit(K_STAR, x, y, cos(a) * sp, sin(a) * sp, (5f + 4f * rnd.nextFloat()) * dp, 0.35f + 0.2f * rnd.nextFloat(),
                0.6f + 0.4f * oR[i], 0.6f + 0.4f * oG[i], 0.6f + 0.4f * oB[i], 1f, 260f * dp, 2f, 0f, rnd.nextFloat())
        }
    }

    /** Dernière perle arrivée : feu d'artifice doré sur le score et pluie de confettis qui en retombe. */
    private fun jpFinale() {
        jpFinaleSeq++
        val x = anchorX; val y = anchorY
        emit(K_RING, x, y, 0f, 0f, 20f * dp, 0.55f, 1f, 0.86f, 0.45f, 0.85f, 0f, 0f, 260f * dp, 0.08f)
        emit(K_RING, x, y, 0f, 0f, 12f * dp, 0.70f, 0.70f, 0.95f, 1f, 0.55f, 0f, 0f, 200f * dp, 0.06f)
        emit(K_GLOW, x, y, 0f, 0f, 70f * dp, 0.40f, 1f, 0.92f, 0.65f, 0.65f, 0f, 0f, 60f * dp, 0f)
        starBurst(x, y, 30f * dp, 22)
        for (k in 0 until 26) {
            val a = 1.5708f + (rnd.nextFloat() - 0.5f) * 2.6f
            val sp = (120f + 260f * rnd.nextFloat()) * dp
            hsv(rnd.nextInt(7) / 7f + 0.02f, 0.62f, 1f)
            emit(K_CONF, x + (rnd.nextFloat() - 0.5f) * 30f * dp, y, cos(a) * sp, sin(a) * sp - 160f * dp,
                (4f + 3f * rnd.nextFloat()) * dp, 1.3f + 0.8f * rnd.nextFloat(), hr, hg, hb, 1f, 520f * dp, 1.7f, 0f, rnd.nextFloat())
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
        // (chaque monde y met du sien : grains d'or, neige, vermicelles, petites étoiles)
        if (!light && mode == MODE_PLAY && scene > 0) for (k in 0 until 6) {
            val a = rnd.nextFloat() * 6.2832f
            val sp = max(80f * dp, r * (0.8f + 1.4f * rnd.nextFloat()))
            val x = cx + cos(a) * r * 0.6f; val y = cy + sin(a) * r * 0.6f; val vx = cos(a) * sp; val vy = sin(a) * sp
            when (scene) {
                1 -> emit(K_GLOW, x, y, vx * 0.7f, vy * 0.7f - 40f * dp, (3f + 3f * rnd.nextFloat()) * dp, 0.7f + 0.5f * rnd.nextFloat(), 1f, 0.78f, 0.35f, 1f, -40f * dp, 2f, 0f, 0f)
                2 -> emit(K_STAR, x, y, vx * 0.7f, vy * 0.7f, (4f + 3f * rnd.nextFloat()) * dp, 0.8f + 0.5f * rnd.nextFloat(), 0.85f, 0.96f, 1f, 0.9f, 90f * dp, 2.4f, 0f, rnd.nextFloat())
                3 -> { hsv(rnd.nextFloat(), 0.55f, 1f); emit(K_CONF, x, y, vx, vy - 90f * dp, (3.2f + 1.8f * rnd.nextFloat()) * dp, 0.8f + 0.5f * rnd.nextFloat(), hr, hg, hb, 1f, 560f * dp, 1.6f, 0f, rnd.nextFloat()) }
                else -> { hsv(b.hue + 0.2f * rnd.nextFloat(), 0.35f, 1f); emit(K_STAR, x, y, vx, vy, (5f + 4f * rnd.nextFloat()) * dp, 0.6f + 0.4f * rnd.nextFloat(), hr, hg, hb, 1f, 0f, 2.6f, 0f, rnd.nextFloat()) }
            }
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
        val s = if (mode == MODE_MENU) SCENE_MENU else scene
        if (s == ambScene && aN > 0) return
        ambScene = s
        ambBase = when (s) { 0 -> 40; 1 -> 30; 2 -> 22; 3 -> 30; 4 -> 24; else -> 26 }
        aN = MAX_AMB
        when (s) {
            0 -> { ambR = 0.80f; ambG = 1.00f; ambB = 0.95f }     // plancton
            1 -> { ambR = 1.00f; ambG = 0.86f; ambB = 0.60f }     // pollen doré
            2 -> { ambR = 0.75f; ambG = 0.95f; ambB = 1.00f }     // poudre d'étoiles
            3 -> { ambR = 1.00f; ambG = 0.95f; ambB = 0.98f }     // sucre glace
            4 -> { ambR = 0.90f; ambG = 0.82f; ambB = 1.00f }     // poussière d'étoiles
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
                3 -> { avx[k] = (-4f + 8f * rnd.nextFloat()) * dp; avy[k] = (5f + 9f * rnd.nextFloat()) * dp }
                4 -> { avx[k] = (-8f + 5f * rnd.nextFloat()) * dp; avy[k] = (-2f + 4f * rnd.nextFloat()) * dp }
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
