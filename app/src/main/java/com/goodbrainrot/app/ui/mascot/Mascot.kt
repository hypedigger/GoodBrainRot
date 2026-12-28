package com.goodbrainrot.app.ui.mascot

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * BrainRot, la mascotte : UN personnage vivant, sans rien savoir de l'écran qui le montre.
 *
 * Ce qu'on lui demande :
 *  - [say]     : dire une phrase (les lèvres suivent la voix qu'on entend vraiment, voir [voice]) ;
 *  - [look]    : regarder un point (le doigt de l'enfant), [lookAway] pour rendre son regard ;
 *  - [mood]    : son humeur, qui change sa pose, son visage et ses gestes ;
 *  - [costume] : ce qu'il porte ;
 *  - [dance]   : une note jouée = un pas de danse ;
 *  - [act], [poke], [tickle] : un geste, une caresse, une chatouille ;
 *  - [listen]  : tendre l'oreille à l'enfant qui parle ;
 *  - [disguise] : des accessoires d'emprunt, le temps d'un jeu.
 *
 * [update] fait avancer le temps ; [MascotDraw] le dessine dans n'importe quelle scène OpenGL, [MascotStage] le pose dans
 * un écran Compose. Tout mouvement passe par des ressorts : rien ne saute d'une pose à l'autre, tout rebondit un peu.
 *
 * Les demandes viennent du fil de l'interface, [update] du fil de rendu : tout est protégé par le même verrou.
 */
class Mascot(seed: Long = System.nanoTime(), asZombie: Boolean = com.goodbrainrot.app.ui.ZombieState.active.value) {
    enum class Mood { HAPPY, CALM, PROUD, SURPRISED, LAUGHING, BORED, SLEEPY, ASLEEP, SAD }
    enum class Act(internal val seconds: Float) {
        WAVE(2.3f), CHEER(2.2f), CLAP(1.9f), HOP(0.9f), YAWN(2.8f), THINK(2.4f), STRETCH(2.4f), SPIN(1.0f), LOOK_AROUND(3.0f), TAP_FOOT(2.6f), SHOW_OFF(2.4f), BOW(1.7f),
        /** Grimaces : la langue tirée en louchant, les joues gonflées, un clin d'œil. */
        TONGUE(1.9f), PUFF(1.8f), WINK(1.4f)
    }

    /** Ce que la voix fait en ce moment : [open] 0..1, [wide] de -1 (« ou ») à 1 (« i »). */
    class Mouth { @JvmField var open = 0f; @JvmField var wide = 0f }
    /** La voix de la mascotte. L'appli branche la sienne ([MascotVoice]) ; sans voix, elle reste muette. */
    interface Voice {
        /** Dit [text] ; faux si rien ne sera entendu (son coupé, une autre voix parle déjà…). */
        fun say(text: String): Boolean
        /** Remplit [m] ; faux quand elle ne parle pas. */
        fun read(m: Mouth): Boolean
    }

    var voice: Voice? = null
    @Volatile var mood: Mood = Mood.HAPPY
        set(v) { synchronized(this) { if (field != v) { field = v; moodTime = 0f } } }
    @Volatile var costume: Costume = Costume.NONE
        set(v) { if (field != v) { field = v; synchronized(this) { vel[SQUASH] -= 3.2f } } }

    /** Déguisement d'un jeu (jamais enregistré, contrairement au [costume]). */
    @Volatile internal var disguise: Disguise? = null
        set(v) { if (field !== v) { field = v; synchronized(this) { vel[SQUASH] -= 2.6f } } }

    /** Elle écoute : la force de ce qu'elle entend, 0..1 ; négatif : elle n'écoute plus. [toward] : le côté d'où vient la voix. */
    @Synchronized fun listen(level: Float, toward: Float = -1f) { hear = level; hearSide = if (toward < 0f) -1 else 1 }

    /** Elle marche (0 : arrêtée, 1 : d'un bon pas) ; l'écran la déplace. */
    @Volatile var walk = 0f
    /** Elle porte quelque chose devant elle, des deux mains (0 à 1). */
    @Volatile var carry = 0f

    /** L'œuf de Pâques de l'accueil : verte, recousue, les bras devant elle. Changée à l'accueil, elle l'est dans tous les jeux. */
    @Volatile var undead = asZombie
        set(v) { if (field != v) { field = v; synchronized(this) { vel[SQUASH] -= 5.5f; wobble = 0.05f; if (v) act(Act.SPIN) else act(Act.CHEER) } } }
    internal var zombie = if (asZombie) 1f else 0f; private set

    /** Dit [text] en bougeant les lèvres ; faux si elle doit se taire. */
    fun say(text: String): Boolean = voice?.say(text) == true

    /** Regarde ce point : (0, 0) = droit devant, 1 = une hauteur de mascotte vers la droite / le haut. */
    @Synchronized fun look(x: Float, y: Float) { lookX = x.coerceIn(-2.5f, 2.5f); lookY = y.coerceIn(-2.5f, 2.5f); lookHold = 1.6f }
    @Synchronized fun lookAway() { lookHold = 0f }

    @Synchronized fun act(a: Act) { act = a; actTime = 0f }

    /** On la touche, à (x, y) de son centre (mêmes unités que [look]) : elle s'enfonce sous le doigt. */
    @Synchronized fun poke(x: Float, y: Float) {
        vel[SQUASH] -= if (y > 0f) 4.2f else 2.2f
        vel[ROLL] += -x * 2.6f; vel[LEAN] += -x * 2.2f; wobble = min(wobble + 0.030f, 0.05f)
        blinkAt = 0f
        laugh = max(laugh, 0.55f)
    }

    /** Chatouille : elle se tortille de rire, de plus en plus fort tant que ça dure. */
    @Synchronized fun tickle(strength: Float = 1f) { laugh = min(laugh + 0.5f * strength, 2.2f); wobble = min(wobble + 0.012f, 0.045f) }

    /** Une note vient d'être jouée : un pas de danse. [pitch] 0 (grave) .. 1 (aigu), [force] 0..1. */
    @Synchronized fun dance(pitch: Float, force: Float = 0.7f) = dancer.hit(pitch.coerceIn(0f, 1f), force.coerceIn(0.1f, 1f))
    @Synchronized fun stopDancing() = dancer.stop()
    val dancing: Boolean get() = dancer.level > 0.05f

    /** Entrée et sortie : 1 = là, 0 = partie. [enter] la fait apparaître d'un bond, [leave] rentrer dans le sol. */
    @Synchronized fun enter() { here = true; if (presence < 0.05f) { cur[SQUASH] = 0.5f; vel[SQUASH] = 6f; jump(2.6f) } }
    @Synchronized fun leave() { here = false }
    @JvmField @Volatile var presence = 0f

    // ===================================================================================== le mouvement
    internal val cur = FloatArray(COUNT)
    private val vel = FloatArray(COUNT)
    private val tgt = FloatArray(COUNT)
    internal var time = 0f; private set
    internal var wobble = 0f; private set
    internal var breath = 0f; private set
    /** Hauteur des pieds au-dessus du sol. */
    internal var air = 0f; private set
    private var airV = 0f
    private var crouch = -1f; private var crouchV = 0f
    private var here = true

    private val rnd = Random(seed)
    private var moodTime = 0f
    private var lookX = 0f; private var lookY = 0f; private var lookHold = 0f
    private var idleX = 0f; private var idleY = 0f; private var idleAt = 0f
    private var blinkAt = 1.5f; private var blink = -1f; private var twice = false
    private var act: Act? = null; private var actTime = 0f
    private var laugh = 0f
    private val mouth = Mouth(); private var talk = 0f; private var talkSide = 1f; private var talkBeat = 0f; private var loudSlow = 0f
    private val dancer = Dancer()
    private var hear = -1f; private var hearSide = -1; private var ear = 0f; private var hearSlow = 0f

    init {
        rest(); System.arraycopy(tgt, 0, cur, 0, COUNT)
    }

    /** Saute avec un élan : elle s'accroupit d'abord. */
    private fun jump(v: Float) { if (air <= 0.001f && crouch < 0f) { crouch = 0.12f; crouchV = v } }

    private fun mix(c: Int, v: Float, w: Float) { tgt[c] += (v - tgt[c]) * w }
    private fun arm(side: Int, x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, w: Float) {
        val o = if (side < 0) ARM_L else ARM_R
        mix(o, x, w); mix(o + 1, y, w); mix(o + 2, z, w); mix(o + 3, dx, w); mix(o + 4, dy, w); mix(o + 5, dz, w)
    }
    private fun foot(side: Int, x: Float, y: Float, z: Float, pitch: Float, w: Float) {
        val o = if (side < 0) FOOT_L else FOOT_R
        mix(o, x, w); mix(o + 1, y, w); mix(o + 2, z, w); mix(o + 3, pitch, w)
    }

    private fun rest() {
        java.util.Arrays.fill(tgt, 0f)
        tgt[SQUASH] = 1f; tgt[EYE_L] = 1f; tgt[EYE_R] = 1f; tgt[PUPIL] = 1f
        tgt[M_WIDE] = 0.172f; tgt[M_SMILE] = 1f; tgt[LID] = 1f; tgt[CHEEK] = 0.3f
        for (s in intArrayOf(-1, 1)) { arm(s, 1.24f, -0.47f, 0.30f, 0.30f, -0.90f, 0.25f, 1f); foot(s, 0.36f, 0f, 0.02f, 0f, 1f) }
    }

    @Synchronized fun update(dt0: Float) {
        val dt = dt0.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        time += dt; moodTime += dt
        val t = time
        presence += ((if (here) 1f else 0f) - presence) * (1f - exp(-dt * (if (here) 14f else 20f)))
        if (abs(presence - (if (here) 1f else 0f)) < 0.004f) presence = if (here) 1f else 0f

        rest()
        laugh = max(0f, laugh - dt * 0.75f)
        val m = if (laugh > 0.25f) Mood.LAUGHING else mood
        breathe(m, dt)
        idle(m, t)
        moodPose(m, t)
        zombie += ((if (undead) 1f else 0f) - zombie) * (1f - exp(-dt * 5f)); if (zombie < 0.004f && !undead) zombie = 0f
        if (zombie > 0f && m != Mood.ASLEEP && m != Mood.LAUGHING) shamble(t, zombie)
        actPose(dt)
        attend(dt)
        speak(dt)
        dancer.pose(dt)
        stroll(dt)
        eyes(m, dt)
        fly(dt)
        springs(dt)
        wobble *= exp(-dt * 2.6f)
    }

    private fun breathe(m: Mood, dt: Float) {
        val pace = when (m) { Mood.ASLEEP -> 1.25f; Mood.SLEEPY -> 1.6f; Mood.LAUGHING -> 7f; else -> 2.3f }
        val depth = when (m) { Mood.ASLEEP -> 0.034f; Mood.SLEEPY -> 0.024f; else -> 0.013f }
        breathPhase += dt * pace
        breath = depth * sin(breathPhase)
        tgt[SQUASH] += breath * 0.8f
        for (o in intArrayOf(ARM_L, ARM_R)) tgt[o + 1] += breath * 1.4f
    }
    private var breathPhase = 0f

    /** Elle ne tient jamais tout à fait immobile : le poids passe d'un pied sur l'autre. */
    private fun idle(m: Mood, t: Float) {
        val k = if (m == Mood.ASLEEP) 0.25f else 1f
        tgt[ROLL] += k * 0.030f * sin(t * 0.83f); tgt[LEAN] += k * 0.045f * sin(t * 0.83f + 0.5f); tgt[BODY_X] += k * 0.018f * sin(t * 0.83f)
        tgt[ARM_L] += k * 0.03f * sin(t * 1.1f); tgt[ARM_R] += k * 0.03f * sin(t * 0.97f + 1f)
    }

    private fun moodPose(m: Mood, t: Float) {
        when (m) {
            Mood.HAPPY -> { tgt[M_OPEN] = 0.42f; tgt[M_WIDE] = 0.165f; tgt[BROW_L] = 0.02f; tgt[BROW_R] = 0.02f; tgt[BROW_TL] = 0.20f; tgt[BROW_TR] = 0.20f }
            Mood.CALM -> { tgt[M_SMILE] = 0.9f; tgt[M_WIDE] = 0.125f; tgt[BROW_TL] = 0.10f; tgt[BROW_TR] = 0.10f }
            Mood.PROUD -> {
                tgt[M_OPEN] = 0.30f; tgt[M_WIDE] = 0.19f; tgt[LOW] = 0.55f; tgt[CHEEK] = 0.7f; tgt[PITCH] -= 0.10f; tgt[SQUASH] += 0.035f
                tgt[BROW_L] = 0.05f; tgt[BROW_R] = 0.05f; tgt[BROW_TL] = 0.15f; tgt[BROW_TR] = 0.15f
                for (s in SIDES) arm(s, 1.12f, -0.38f, 0.52f, -0.85f, -0.25f, 0.45f, 1f)           // les poings sur les hanches
            }
            Mood.SURPRISED -> {
                tgt[EYE_L] = 1.13f; tgt[EYE_R] = 1.13f; tgt[PUPIL] = 0.80f; tgt[M_OPEN] = 0.55f; tgt[M_ROUND] = 1f; tgt[M_WIDE] = 0.15f; tgt[M_SMILE] = 0f
                tgt[BROW_L] = 0.10f; tgt[BROW_R] = 0.10f; tgt[SQUASH] += 0.05f
                for (s in SIDES) arm(s, 1.30f, 0.02f, 0.42f, 0.35f, 0.90f, 0.20f, 0.9f)
            }
            Mood.LAUGHING -> {
                val k = min(1f, 0.35f + laugh * 0.65f).let { if (mood == Mood.LAUGHING) 1f else it }
                val h = abs(sin(t * 10.5f))
                tgt[TIGHT] = if (k > 0.75f) 1f else 0f; tgt[EYE_L] = 0f; tgt[EYE_R] = 0f; tgt[LID] = 1f
                tgt[M_OPEN] = 0.72f + 0.22f * h; tgt[M_WIDE] = 0.215f; tgt[M_SMILE] = 1.3f; tgt[CHEEK] = 1f
                tgt[SQUASH] += -0.055f + 0.075f * h * k; tgt[PITCH] -= 0.13f * k; tgt[ROLL] += 0.10f * k * sin(t * 3.4f); tgt[LEAN] += 0.10f * k * sin(t * 3.4f + 0.6f)
                tgt[BROW_L] = 0.03f; tgt[BROW_R] = 0.03f; tgt[BROW_TL] = -0.12f; tgt[BROW_TR] = -0.12f
                for (s in SIDES) arm(s, 1.05f, -0.42f + 0.05f * h, 0.66f, -0.95f, -0.15f, 0.30f, k)     // les mains sur le ventre
                if (k > 0.8f) foot(if (sin(t * 5.2f) > 0f) 1 else -1, 0.40f, 0.10f, 0.05f, -0.25f, 1f)
            }
            Mood.BORED -> {
                val sigh = sigh(moodTime)
                tgt[EYE_L] = 0.55f; tgt[EYE_R] = 0.55f; tgt[LID] = -0.2f; tgt[M_SMILE] = -0.55f; tgt[M_WIDE] = 0.10f; tgt[CHEEK] = 0.05f
                tgt[BROW_L] = -0.035f; tgt[BROW_R] = -0.005f; tgt[BROW_TL] = 0.05f; tgt[BROW_TR] = 0.22f
                tgt[SQUASH] += -0.07f + 0.09f * sigh; tgt[PITCH] += 0.09f; tgt[ROLL] += 0.07f; tgt[M_OPEN] += 0.18f * sigh; tgt[M_ROUND] += 0.7f * sigh
                arm(-1, 1.20f, -0.56f, 0.32f, 0.15f, -0.98f, 0.12f, 1f)
                arm(1, 0.98f, -0.22f, 0.86f, -0.60f, 0.72f, 0.05f, 1f)                                  // la joue dans la main
                val tap = if (moodTime % 6f > 3f) max(0f, sin(t * 9f)) else 0f
                foot(1, 0.40f, 0f, 0.06f, -0.38f * tap, 1f)
            }
            Mood.SLEEPY -> {
                val nod = nod(moodTime)
                tgt[EYE_L] = 0.42f - 0.42f * nod; tgt[EYE_R] = 0.36f - 0.36f * nod; tgt[LID] = -0.6f; tgt[M_SMILE] = 0.35f; tgt[M_WIDE] = 0.09f
                tgt[BROW_L] = 0.02f; tgt[BROW_R] = 0.02f; tgt[BROW_TL] = 0.28f; tgt[BROW_TR] = 0.28f
                tgt[PITCH] += 0.04f + 0.20f * nod; tgt[SQUASH] += -0.05f - 0.05f * nod; tgt[ROLL] += 0.05f * sin(t * 0.6f)
                for (s in SIDES) arm(s, 1.17f, -0.58f, 0.26f, 0.05f, -0.99f, 0.10f, 1f)
            }
            Mood.ASLEEP -> {
                tgt[EYE_L] = 0f; tgt[EYE_R] = 0f; tgt[LID] = -1f; tgt[M_SMILE] = 0.2f; tgt[M_WIDE] = 0.080f
                tgt[M_OPEN] = 0.20f + 4.5f * max(0f, breath); tgt[M_ROUND] = 1f
                tgt[SQUASH] += -0.10f; tgt[PITCH] += 0.10f; tgt[ROLL] += 0.13f; tgt[LEAN] += 0.10f
                tgt[BROW_TL] = 0.16f; tgt[BROW_TR] = 0.16f; tgt[BROW_L] = -0.01f; tgt[BROW_R] = -0.01f
                for (s in SIDES) arm(s, 1.13f, -0.60f, 0.24f, -0.05f, -0.99f, 0.10f, 1f)
            }
            Mood.SAD -> {
                tgt[EYE_L] = 0.86f; tgt[EYE_R] = 0.86f; tgt[PUPIL] = 1.10f; tgt[M_SMILE] = -1f; tgt[M_WIDE] = 0.10f; tgt[CHEEK] = 0f
                tgt[BROW_TL] = 0.50f; tgt[BROW_TR] = 0.50f; tgt[SQUASH] -= 0.05f; tgt[PITCH] += 0.10f
                for (s in SIDES) arm(s, 1.14f, -0.60f, 0.30f, -0.05f, -0.98f, 0.18f, 1f)
            }
        }
    }
    /** Un long soupir toutes les sept secondes ; une tête qui tombe puis se redresse. */
    private fun sigh(t: Float): Float { val c = t % 7f; return if (c < 1.6f) sin(c / 1.6f * PI.toFloat()) else 0f }
    private fun nod(t: Float): Float { val c = t % 5.5f; return if (c < 2.6f) MascotGeo.smooth(c / 2.6f) else MascotGeo.smooth(1f - (c - 2.6f) / 0.25f) }

    /** La démarche du zombie, sur place : les bras tendus, les mains qui pendent, le corps qui tangue. */
    private fun shamble(t: Float, w: Float) {
        val s = sin(t * 1.9f)
        for (k in SIDES) arm(k, 0.70f, 0.06f + 0.07f * sin(t * 1.9f + (if (k > 0) 0.9f else 0f)), 1.22f, 0.02f, -0.62f, 0.55f, w)
        tgt[ROLL] += 0.085f * s * w; tgt[LEAN] += 0.09f * s * w; tgt[YAW] += 0.06f * sin(t * 0.95f) * w; tgt[PITCH] += 0.05f * w
        mix(M_OPEN, 0.40f + 0.12f * sin(t * 1.3f), w); mix(M_SMILE, 0.45f, w); mix(M_WIDE, 0.175f, w); mix(CHEEK, 0.15f, w)
        mix(BROW_L, 0.09f, w); mix(BROW_R, -0.01f, w); mix(BROW_TL, 0.25f, w); mix(BROW_TR, -0.10f, w)
    }

    private fun actPose(dt: Float) {
        val a = act ?: return
        val before = actTime; actTime += dt
        val t = actTime; val n = a.seconds
        if (t >= n) { act = null; return }
        val w = MascotGeo.smooth(t / 0.16f) * MascotGeo.smooth((n - t) / 0.22f)
        fun at(x: Float) = before < x && t >= x
        when (a) {
            Act.WAVE -> {
                val s = sin(t * 11f)
                arm(1, 1.40f + 0.10f * s, 0.20f, 0.26f, 0.22f + 0.55f * s, 0.95f, 0.12f, w)
                mix(ROLL, -0.07f, w); mix(LEAN, -0.10f, w); mix(M_OPEN, 0.72f, w); mix(M_WIDE, 0.19f, w); mix(BROW_L, 0.05f, w); mix(BROW_R, 0.05f, w); mix(CHEEK, 0.7f, w)
                if (at(0.05f)) jump(1.7f)
            }
            Act.CHEER -> {
                val s = sin(t * 13f)
                for (k in SIDES) arm(k, 1.22f + 0.06f * s * k, 0.52f + 0.06f * s, 0.24f, 0.35f, 0.93f, 0.05f, w)
                mix(M_OPEN, 0.95f, w); mix(M_WIDE, 0.20f, w); mix(LOW, 0.8f, w); mix(CHEEK, 1f, w); mix(BROW_L, 0.06f, w); mix(BROW_R, 0.06f, w)
                if (at(0.05f) || at(0.72f) || at(1.39f)) jump(2.9f)
            }
            Act.CLAP -> {
                val c = 0.5f + 0.5f * sin(t * 17f)
                for (k in SIDES) arm(k, 0.34f + 0.22f * c, -0.12f, 1.22f, -0.35f, 0.80f, 0.45f, w)
                mix(SQUASH, 1f + 0.05f * c, w); mix(M_OPEN, 0.75f, w); mix(M_WIDE, 0.19f, w); mix(LOW, 0.7f, w); mix(CHEEK, 0.9f, w)
            }
            Act.HOP -> if (at(0.02f)) jump(2.9f)
            Act.YAWN -> {
                val o = MascotGeo.smooth(t / 0.9f) * MascotGeo.smooth((n - t) / 0.7f)
                mix(M_OPEN, 1.05f, o); mix(M_ROUND, 1f, o); mix(M_WIDE, 0.165f, o); mix(M_SMILE, 0f, o); mix(EYE_L, 0f, o); mix(EYE_R, 0f, o); mix(LID, 0.4f, o)
                mix(PITCH, -0.18f, o); mix(SQUASH, 1.07f, o); mix(BROW_L, 0.08f, o); mix(BROW_R, 0.08f, o)
                arm(1, 0.66f, 0.02f, 1.12f, -0.75f, 0.45f, 0.20f, o)
            }
            Act.THINK -> {
                arm(1, 0.70f, -0.34f, 1.05f, -0.45f, 0.85f, 0.15f, w); arm(-1, 0.86f, -0.52f, 0.86f, -0.95f, 0.05f, 0.25f, w)
                mix(GAZE_X, 0.45f, w); mix(GAZE_Y, 0.85f, w); mix(ROLL, -0.09f, w); mix(M_OPEN, 0f, w); mix(M_WIDE, 0.07f, w); mix(M_SMILE, 0.2f, w); mix(BROW_L, 0.07f, w); mix(BROW_TR, -0.15f, w)
            }
            Act.STRETCH -> {
                for (k in SIDES) arm(k, 1.02f, 0.72f, 0.12f, 0.15f, 0.98f, 0f, w)
                mix(SQUASH, 1.13f, w); mix(EYE_L, 0f, w); mix(EYE_R, 0f, w); mix(LID, 1f, w); mix(M_OPEN, 0.25f, w)
                mix(ROLL, 0.10f * sin(t * 2.6f), w)
            }
            Act.SPIN -> { spin = MascotGeo.smooth(t / n) * 2f * PI.toFloat(); for (k in SIDES) arm(k, 1.44f, 0.05f, 0.05f, 0.95f, 0.25f, 0f, w); if (at(0.02f)) jump(2.4f) }
            Act.LOOK_AROUND -> { val s = sin(t * 2.1f); mix(GAZE_X, s, w); mix(YAW, 0.38f * s, w); mix(BROW_L, 0.05f, w); mix(BROW_R, 0.05f, w); mix(M_OPEN, 0f, w); mix(M_WIDE, 0.08f, w) }
            Act.TAP_FOOT -> { foot(1, 0.40f, 0f, 0.05f, -0.42f * max(0f, sin(t * 12f)), w); mix(ROLL, 0.05f, w) }
            Act.SHOW_OFF -> {
                // un tour sur soi pour montrer son costume, puis une pose
                spin = MascotGeo.smooth(t / 1.1f) * 2f * PI.toFloat()
                if (at(0.02f)) jump(2.2f)
                val p = MascotGeo.smooth((t - 0.9f) / 0.2f) * w
                arm(1, 1.12f, -0.36f, 0.52f, -0.85f, -0.25f, 0.45f, p); arm(-1, 1.34f, 0.42f, 0.24f, 0.50f, 0.85f, 0.10f, p)
                mix(M_OPEN, 0.6f, p); mix(M_WIDE, 0.19f, p); mix(LOW, 0.6f, p); mix(LEAN, 0.14f, p); mix(ROLL, 0.08f, p)
            }
            Act.TONGUE, Act.PUFF, Act.WINK -> Unit
            Act.BOW -> { val o = sin(MascotGeo.smooth(t / n) * PI.toFloat()); mix(PITCH, 0.48f, o); mix(SQUASH, 0.93f, o); arm(1, 0.75f, -0.30f, 0.95f, -0.90f, 0.10f, 0.20f, w); arm(-1, 1.35f, -0.25f, -0.10f, 0.80f, -0.35f, -0.40f, w) }
        }
        // (les grimaces : à la suite du reste, elles ne bougent que le visage et les mains)
        if (a == Act.TONGUE) {
            val s = sin(t * 9f)
            mix(TONGUE, 1f + 0.15f * s, w); mix(CROSS, 1f, w); mix(M_OPEN, 0.42f, w); mix(M_WIDE, 0.185f, w); mix(M_ROUND, 0f, w); mix(EYE_L, 1.12f, w); mix(EYE_R, 1.12f, w)
            mix(GAZE_X, 0f, w); mix(GAZE_Y, -0.35f, w); mix(ROLL, 0.12f * sin(t * 4.5f), w); mix(CHEEK, 0.9f, w)
            for (k in SIDES) arm(k, 1.40f, 0.14f, 0.30f, 0.45f + 0.35f * s, 0.88f, 0.10f, w)
        }
        if (a == Act.PUFF) {
            val s = sin(t * 26f) * MascotGeo.smooth((t - 0.5f) / 0.5f)
            mix(CHEEK, 1f, w); mix(M_OPEN, 0f, w); mix(M_WIDE, 0.045f, w); mix(M_SMILE, -0.3f, w); mix(EYE_L, 1.13f, w); mix(EYE_R, 1.13f, w); mix(PUPIL, 0.85f, w)
            mix(SQUASH, 0.90f + 0.012f * s, w); mix(BROW_L, 0.10f, w); mix(BROW_R, 0.10f, w); mix(CROSS, 0.35f, w)
            for (k in SIDES) arm(k, 0.98f, -0.20f, 0.92f, -0.55f, 0.80f, 0.10f, w)
        }
        if (a == Act.WINK) {
            mix(EYE_L, 0f, w); mix(LID, 1f, w); mix(M_OPEN, 0.5f, w); mix(M_WIDE, 0.19f, w); mix(ROLL, 0.12f, w); mix(BROW_R, 0.09f, w); mix(CHEEK, 0.9f, w)
            arm(1, 1.24f, 0.02f, 0.72f, 0.15f, 0.92f, 0.35f, w)
        }
        if (a != Act.SPIN && a != Act.SHOW_OFF) spin = 0f
    }
    private var stepPhase = 0f
    /** La marche : un pied après l'autre, le corps qui se dandine et rebondit ; et les mains sous ce qu'elle porte. */
    private fun stroll(dt: Float) {
        val w = walk.coerceIn(0f, 1f)
        if (w > 0.01f) {
            stepPhase += dt * STEP * (0.55f + 0.45f * w)
            for (s in SIDES) { val p = stepPhase + (if (s > 0) 0f else PI.toFloat()); val up = max(0f, cos(p)); foot(s, 0.30f, 0.20f * up, 0.34f * sin(p), 0.42f * sin(p - 0.7f) * -1f * (0.4f + 0.6f * up), w) }
            val b = abs(sin(stepPhase)); tgt[SQUASH] += (0.045f - 0.075f * b) * w; tgt[ROLL] += 0.085f * sin(stepPhase) * w; tgt[TWIST] += 0.10f * sin(stepPhase) * w; tgt[PITCH] += 0.05f * w; tgt[YAW] *= 1f - 0.8f * w
            if (carry < 0.5f) for (s in SIDES) { val a = sin(stepPhase + (if (s > 0) PI.toFloat() else 0f)); arm(s, 1.24f, -0.42f + 0.05f * a, 0.26f + 0.42f * a, 0.25f, -0.80f, 0.15f + 0.6f * a, w) }
        }
        val c = carry.coerceIn(0f, 1f)
        if (c > 0.01f) { for (s in SIDES) arm(s, 0.86f, -0.60f, 1.02f, -0.50f, 0.10f, 0.85f, c); mix(PITCH, tgt[PITCH] - 0.07f, c) }
    }
    /** Tour complet en cours (radians). */
    internal var spin = 0f; private set

    /** Elle tend l'oreille : la main derrière le casque, les yeux qui s'ouvrent avec la voix, la tête penchée vers l'enfant. */
    private fun attend(dt: Float) {
        val on = hear >= 0f && laugh < 0.25f
        ear += ((if (on) 1f else 0f) - ear) * (1f - exp(-dt * 7f))
        hearSlow += (max(0f, hear) - hearSlow) * (1f - exp(-dt * (if (hear > hearSlow) 22f else 6f)))
        if (ear < 0.01f) return
        val k = hearSlow; val s = hearSide.toFloat(); val w = ear * (if (act == null) 1f else 0.25f)
        mix(M_OPEN, 0.10f + 0.34f * k, w); mix(M_ROUND, 0.35f + 0.65f * k, w); mix(M_WIDE, 0.115f, w); mix(M_SMILE, 0.7f - 0.6f * k, w)
        tgt[EYE_L] += 0.15f * k * w; tgt[EYE_R] += 0.15f * k * w; tgt[PUPIL] += 0.10f * k * w
        tgt[BROW_L] += (0.03f + 0.09f * k) * w; tgt[BROW_R] += (0.03f + 0.09f * k) * w
        tgt[LEAN] += (0.05f + 0.20f * k) * s * w; tgt[ROLL] += (0.03f + 0.07f * k) * s * w; tgt[YAW] += 0.14f * s * w
        val up = w * MascotGeo.smooth(k * 2.2f)
        arm(hearSide, 1.36f, 0.06f, 0.44f, -0.12f, 0.95f, 0.18f, up)
    }

    /** Les lèvres, et tout ce qui accompagne la parole : sourcils, mains, petits hochements. */
    private fun speak(dt: Float) {
        val on = voice?.read(mouth) == true
        if (!on) { mouth.open = 0f; mouth.wide = 0f }
        talk += ((if (on) 1f else 0f) - talk) * (1f - exp(-dt * 12f))
        if (talk < 0.01f) return
        val o = mouth.open
        loudSlow += (o - loudSlow) * (1f - exp(-dt * 3.5f))
        // un mot plus fort que les autres : un geste de la main, d'un côté puis de l'autre
        talkBeat -= dt
        if (o > loudSlow + 0.22f && talkBeat < 0f) { talkBeat = 0.55f; talkSide = -talkSide; vel[SQUASH] += 0.9f }
        val round = max(0f, -mouth.wide); val wide = max(0f, mouth.wide)
        mix(M_OPEN, 0.06f + 0.86f * o, talk)
        mix(M_WIDE, 0.150f + 0.045f * wide - 0.030f * round, talk)
        mix(M_ROUND, 0.10f + 0.90f * round, talk)
        mix(M_SMILE, 0.75f, talk)
        tgt[BROW_L] += 0.05f * o * talk; tgt[BROW_R] += 0.05f * o * talk
        tgt[PITCH] += (0.03f - 0.07f * o) * talk; tgt[ROLL] += 0.035f * talkSide * talk
        tgt[SQUASH] += 0.025f * o * talk
        if (act == null && dancer.level < 0.05f) {
            val g = talk * MascotGeo.smooth(talkBeat / 0.35f)
            arm(if (talkSide > 0f) 1 else -1, 1.26f, -0.12f, 0.56f, 0.45f, 0.62f, 0.55f, 0.85f * g)
        }
    }

    private fun eyes(m: Mood, dt: Float) {
        val awake = m != Mood.ASLEEP
        // regard : le doigt d'abord ; sinon de petits coups d'œil, le plus souvent vers l'enfant
        lookHold -= dt; idleAt -= dt
        if (idleAt < 0f) {
            idleAt = 0.7f + rnd.nextFloat() * 2.4f
            if (rnd.nextFloat() < 0.55f) { idleX = 0f; idleY = 0f } else { idleX = (rnd.nextFloat() - 0.5f) * 1.3f; idleY = (rnd.nextFloat() - 0.4f) * 0.8f }
        }
        val on = lookHold > 0f && awake
        val gx = if (on) lookX else idleX; val gy = if (on) lookY else idleY
        val l = max(1f, hypot(gx, gy))
        if (act != Act.THINK && act != Act.LOOK_AROUND) { tgt[GAZE_X] = gx / l; tgt[GAZE_Y] = gy / l }
        val body = if (on) 1f else 0.35f
        tgt[YAW] += (gx * 0.30f).coerceIn(-0.55f, 0.55f) * body; tgt[PITCH] -= (gy * 0.13f).coerceIn(-0.26f, 0.22f) * body
        if (dancer.level > 0.05f) tgt[YAW] *= 0.5f
        // clignements : irréguliers, parfois deux de suite
        blinkAt -= dt
        if (blinkAt < 0f && blink < 0f) { blink = 0f; twice = !twice && rnd.nextFloat() < 0.22f; blinkAt = if (twice) 0.24f else 1.6f + rnd.nextFloat() * 3.6f }
        if (blink >= 0f) {
            blink += dt / 0.17f
            val c = if (blink < 0.4f) 1f - blink / 0.4f else (blink - 0.4f) / 0.6f
            if (blink >= 1f) blink = -1f else { val k = c.coerceIn(0f, 1f); blinkK = k }
        } else blinkK = 1f
    }
    /** 0 au plus fort du clignement. Hors ressorts : une paupière est plus vive que tout le reste. */
    internal var blinkK = 1f; private set

    private fun fly(dt: Float) {
        if (crouch >= 0f) { crouch -= dt; tgt[SQUASH] -= 0.20f; if (crouch < 0f) { airV = crouchV; air = 0.002f; vel[SQUASH] += 2.6f } }
        if (air > 0f || airV > 0f) {
            airV -= 10.5f * dt; air += airV * dt
            tgt[SQUASH] += min(0.10f, abs(airV) * 0.032f)
            foot(-1, 0.33f, 0f, -0.04f, 0.42f, min(1f, air * 7f)); foot(1, 0.33f, 0f, -0.04f, 0.42f, min(1f, air * 7f))
            if (air <= 0f) { vel[SQUASH] -= min(5.2f, -airV * 1.55f); wobble = min(0.05f, wobble + 0.008f * -airV); air = 0f; airV = 0f }
        }
    }

    private fun springs(dt: Float) {
        // pas fixes : même rebond à 30 et à 60 images par seconde
        val n = max(1, (dt / 0.0042f + 0.99f).toInt()); val h = dt / n
        for (c in 0 until COUNT) {
            val w = FREQ[c]; val z = DAMP[c]; var x = cur[c]; var v = vel[c]; val g = tgt[c]
            for (i in 0 until n) { v += (w * w * (g - x) - 2f * z * w * v) * h; x += v * h }
            cur[c] = x; vel[c] = v
        }
        cur[SQUASH] = cur[SQUASH].coerceIn(0.62f, 1.32f)
    }

    // ===================================================================================== la danse
    /**
     * Elle danse sur ce que l'enfant joue, pas sur un métronome : CHAQUE note la fait passer à la pose suivante, et les
     * ressorts font le reste. Impossible d'être à côté du rythme. Les graves l'abaissent, les aigus la soulèvent ; une
     * rafale la fait tourner ; quand la musique s'arrête, elle salue.
     */
    private inner class Dancer {
        var level = 0f
        private var last = 9f; private var step = 0; private var side = 1; private var hits = 0; private var move = 0
        private var pitch = 0.5f; private var force = 0.7f; private var fast = 0; private var pulse = 0f; private var period = 0.5f; private var phase = 0f

        fun hit(p: Float, f: Float) {
            val gap = last
            pitch += (p - pitch) * 0.6f; force = f
            pulse = 1f; vel[SQUASH] -= 1.5f + 1.3f * f
            level = min(1f, level + if (gap > 3f) 0.75f else 0.35f)
            laugh = 0f
            if (gap < 0.13f) { fast++; return }                       // un accord ou un trille : une seule pose
            last = 0f; hits++
            if (gap in 0.2f..1.4f) period += (gap - period) * 0.35f
            fast = if (gap < 0.24f) fast + 1 else 0
            if (gap < 0.20f && step % 2 == 1) { step++; return }
            step++; side = -side; phase = 0f
            if (hits % 8 == 0) move = (move + 1 + rnd.nextInt(MOVES - 1)) % MOVES
            if (hits % 24 == 0 || fast == 6) { act = Act.SPIN; actTime = 0f; fast = 0 }
            else if (f > 0.85f || p > 0.86f || move == 3) jump(1.5f + 1.0f * f)
        }

        fun stop() { if (level > 0.4f && hits > 6) { act = Act.BOW; actTime = 0f }; level = 0f; hits = 0; last = 9f }

        fun pose(dt: Float) {
            last += dt; phase += dt
            pulse *= exp(-dt * 5f)
            if (last > 2.2f) {
                if (level > 0.5f && hits > 11) { act = Act.BOW; actTime = 0f }
                if (level > 0f) { level = max(0f, level - dt * 1.6f); if (level == 0f) hits = 0 }
            }
            val w = MascotGeo.smooth(level)
            if (w < 0.01f || act == Act.SPIN || act == Act.BOW) return
            val s = side.toFloat(); val hi = pitch - 0.5f
            // entre deux notes, elle garde le balancement
            val groove = sin(min(phase / period, 2.5f) * PI.toFloat()) * 0.35f
            mix(M_OPEN, 0.50f + 0.40f * pulse, w); mix(M_WIDE, 0.185f, w); mix(LOW, 0.45f, w); mix(CHEEK, 0.8f, w)
            mix(BROW_L, 0.05f + 0.04f * pulse, w); mix(BROW_R, 0.05f + 0.04f * pulse, w)
            tgt[SQUASH] += (0.07f * hi - 0.03f * groove) * w
            when (move) {
                0 -> { // de côté, un bras en l'air
                    mix(ROLL, -0.17f * s, w); mix(LEAN, 0.32f * s, w); mix(BODY_X, 0.13f * s, w)
                    arm(side, 1.28f, 0.50f + 0.25f * hi, 0.26f, 0.42f, 0.90f, 0.05f, w); arm(-side, 1.30f, -0.34f, 0.38f, 0.60f, -0.70f, 0.30f, w)
                    foot(-side, 0.52f, 0.02f, 0.06f, 0.30f, w)
                }
                1 -> { // le twist : les poings ramenés, tout le corps tourne
                    mix(YAW, 0.62f * s, w); mix(TWIST, 0.38f * s, w); mix(ROLL, 0.08f * s, w); mix(SQUASH, 0.94f, w)
                    arm(1, 1.12f, -0.18f, 0.62f + 0.14f * s, -0.15f, 0.55f, 0.80f, w); arm(-1, 1.12f, -0.18f, 0.62f - 0.14f * s, -0.15f, 0.55f, 0.80f, w)
                    foot(side, 0.38f, 0.05f, 0.05f, 0.35f, w)
                }
                2 -> { // au pas de course, un genou levé
                    mix(ROLL, -0.11f * s, w); mix(YAW, -0.28f * s, w); mix(LEAN, -0.12f * s, w)
                    foot(side, 0.34f, 0.26f, 0.24f, 0.30f, w); foot(-side, 0.34f, 0f, -0.05f, 0f, w)
                    arm(side, 1.24f, -0.28f, -0.10f, 0.55f, -0.60f, -0.35f, w); arm(-side, 1.20f, 0.12f, 0.58f, 0.10f, 0.85f, 0.40f, w)
                }
                3 -> { // en étoile
                    for (k in SIDES) { arm(k, 1.46f, 0.32f + 0.2f * hi, 0.15f, 0.82f, 0.60f, 0.05f, w); foot(k, 0.56f, 0f, 0.02f, 0.12f, w) }
                    mix(ROLL, 0.10f * s, w); mix(M_OPEN, 0.95f, w)
                }
                4 -> { // les vagues : les deux bras du même côté
                    mix(LEAN, 0.42f * s, w); mix(BODY_X, -0.10f * s, w); mix(ROLL, 0.06f * s, w)
                    arm(side, 1.40f, 0.22f, 0.30f, 0.95f, 0.35f, 0.10f, w); arm(-side, 0.62f, 0.10f, 1.10f, -0.85f, 0.45f, 0.10f, w)
                    foot(side, 0.42f, 0.10f, 0.05f, 0.40f, w)
                }
                else -> { // au plafond, au plancher : les deux bras montent puis descendent
                    val up = if (side > 0) 1f else 0f
                    for (k in SIDES) arm(k, 1.20f + 0.10f * up, -0.42f + 1.02f * up, 0.45f - 0.2f * up, 0.25f, -0.6f + 1.5f * up, 0.40f, w)
                    mix(SQUASH, 0.88f + 0.21f * up, w); mix(PITCH, 0.12f - 0.24f * up, w)
                }
            }
        }
    }

    companion object {
        internal const val BODY_X = 0; internal const val YAW = 1; internal const val PITCH = 2; internal const val ROLL = 3
        internal const val LEAN = 4; internal const val TWIST = 5; internal const val SQUASH = 6
        internal const val ARM_L = 7; internal const val ARM_R = 13       // poignet (x vers l'extérieur, y, z), direction de la main
        internal const val FOOT_L = 19; internal const val FOOT_R = 23    // x vers l'extérieur, y, z, pointe
        internal const val EYE_L = 27; internal const val EYE_R = 28; internal const val LID = 29; internal const val TIGHT = 30; internal const val LOW = 31
        internal const val GAZE_X = 32; internal const val GAZE_Y = 33; internal const val PUPIL = 34
        internal const val BROW_L = 35; internal const val BROW_R = 36; internal const val BROW_TL = 37; internal const val BROW_TR = 38
        internal const val M_OPEN = 39; internal const val M_WIDE = 40; internal const val M_SMILE = 41; internal const val M_ROUND = 42; internal const val CHEEK = 43
        internal const val TONGUE = 44; internal const val CROSS = 45
        internal const val COUNT = 46
        private const val MOVES = 6
        /** Cadence de la marche (radians par seconde). */
        private const val STEP = 10f
        private val SIDES = intArrayOf(-1, 1)

        /** Vivacité et amorti de chaque articulation : le corps rebondit, la bouche et les yeux filent droit. */
        private val FREQ = FloatArray(COUNT) { c -> when (c) {
            SQUASH -> 19f; LEAN, TWIST -> 12f; ROLL, PITCH -> 11f; YAW -> 9f; BODY_X -> 12f
            in ARM_L until FOOT_L -> 17f; in FOOT_L until EYE_L -> 26f
            GAZE_X, GAZE_Y -> 34f; EYE_L, EYE_R, LID -> 26f; TIGHT -> 60f; M_OPEN -> 58f; M_WIDE, M_ROUND, M_SMILE -> 40f
            else -> 20f
        } }
        private val DAMP = FloatArray(COUNT) { c -> when (c) {
            SQUASH -> 0.26f; LEAN, TWIST -> 0.42f; ROLL, PITCH -> 0.55f; YAW -> 0.70f; in ARM_L until FOOT_L -> 0.50f; in FOOT_L until EYE_L -> 0.75f
            GAZE_X, GAZE_Y -> 0.95f; M_OPEN -> 0.85f; else -> 0.9f
        } }
    }
}
