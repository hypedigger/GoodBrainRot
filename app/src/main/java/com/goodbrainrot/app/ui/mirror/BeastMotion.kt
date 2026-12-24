package com.goodbrainrot.app.ui.mirror

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Les grimaces du jeu : ce que l'animal montre, et ce qu'on reconnaît sur le visage de l'enfant. */
internal enum class Funny(private vararg val set: Pair<Int, Float>) {
    ROAR(FaceMood.OPEN to 1f, FaceMood.BROW_DOWN to 0.75f, FaceMood.PITCH to -0.12f),
    SMILE(FaceMood.SMILE to 1f, FaceMood.BLINK_L to 1f, FaceMood.BLINK_R to 1f, FaceMood.BROW_UP to 0.35f, FaceMood.OPEN to 0.30f),
    TONGUE(FaceMood.TONGUE to 1f, FaceMood.OPEN to 0.42f, FaceMood.SMILE to 0.6f, FaceMood.ROLL to 0.13f),
    KISS(FaceMood.KISS to 1f, FaceMood.BROW_UP to 0.5f, FaceMood.BLINK_L to 1f, FaceMood.BLINK_R to 1f),
    WINK(FaceMood.BLINK_R to 1f, FaceMood.SMILE to 0.85f, FaceMood.BROW_UP to 0.3f, FaceMood.ROLL to -0.12f),
    SURPRISE(FaceMood.BROW_UP to 1f, FaceMood.OPEN to 0.62f, FaceMood.KISS to 0.55f);

    fun pose(o: FloatArray) { o.fill(0f); for ((k, v) in set) o[k] = v }
    /** L'enfant fait-il cette grimace ? Généreux : l'idée suffit. */
    fun seen(f: FloatArray): Boolean = when (this) {
        ROAR -> f[FaceMood.OPEN] > 0.72f
        SMILE -> f[FaceMood.SMILE] > 0.68f && f[FaceMood.OPEN] < 0.70f && f[FaceMood.TONGUE] < 0.4f && !WINK.seen(f)
        TONGUE -> f[FaceMood.TONGUE] > 0.55f
        KISS -> f[FaceMood.KISS] > 0.60f && f[FaceMood.OPEN] < 0.35f
        WINK -> abs(f[FaceMood.BLINK_L] - f[FaceMood.BLINK_R]) > 0.55f
        SURPRISE -> f[FaceMood.BROW_UP] > 0.55f && f[FaceMood.OPEN] > 0.15f
    }
}

/** Une grimace tenue un petit instant est reconnue, à chaque fois qu'elle est refaite ; il faut la relâcher entre deux. */
internal class FunnyWatch {
    private val held = FloatArray(Funny.entries.size); private val latched = BooleanArray(Funny.entries.size)
    /** [face] : ce que fait l'enfant, ou null si on ne le voit pas ; [made] est appelé une fois par grimace réussie. */
    fun update(dt: Float, face: FloatArray?, made: (Funny) -> Unit) {
        for (f in Funny.entries) {
            val i = f.ordinal; val here = face != null && f.seen(face)
            held[i] = if (here) held[i] + dt else max(0f, held[i] - dt * 2f)
            if (held[i] > 0.24f && !latched[i]) { latched[i] = true; made(f) }
            if (held[i] <= 0f) latched[i] = false; held[i] = min(held[i], 0.6f)
        }
    }
}

/**
 * Ce que fait l'animal à chaque instant : la grimace qu'on lui demande, sinon le visage de l'enfant, sinon sa petite vie.
 * Kotlin pur. Tout est lissé : une lecture qui saute ne fait jamais sursauter l'animal.
 */
internal class BeastMotion(seed: Int = 7) {
    private val rnd = Random(seed)
    /** La pose affichée, dans l'ordre de [FaceMood]. */
    val cur = FloatArray(FaceMood.COUNT)
    private val want = FloatArray(FaceMood.COUNT); private val pose = FloatArray(FaceMood.COUNT)
    /** Part du miroir : 0 = il s'amuse seul, 1 = il copie. */
    var live = 0f; private set
    var time = 0f; private set
    /** Bras : 0 le long du corps, 1 levés ; gauche et droite de l'écran. */
    var armL = 0.1f; private set
    var armR = 0.1f; private set
    var hop = 0f; private set
    var squash = 1f; private set
    var spin = 0f; private set
    /** Taille à l'arrivée et au départ. */
    var presence = 0f; private set
    /** La tête d'il y a un instant : la crinière et la queue suivent avec retard. */
    val lag = FloatArray(3); private val lagV = FloatArray(3)
    var tail = 0f; private set
    private var hopV = 0f; private var hops = 0; private var squashV = 0f; private var arms = 0f; private var wave = 0f; private var spinTo = 0f
    private var showing: Funny? = null; private var showLeft = 0f
    private var blinkIn = 2f; private var blink = 0f; private var idleIn = 3f; private var glanceIn = 1f; private var gx = 0f; private var gy = 0f
    private var fx = 0f; private var fy = 0f; private var fingerFor = 0f; private var there = true

    fun enter() { there = true; spin -= 2f * PI.toFloat() * 0.6f }
    fun leave() { there = false; spinTo += PI.toFloat() }
    val gone get() = !there && presence < 0.03f
    fun show(f: Funny, seconds: Float = 1.7f) { showing = f; showLeft = seconds; idleIn = 4f + rnd.nextFloat() * 3f }
    val busy get() = showLeft > 0f
    fun party(n: Int = 2) { hops = max(hops, n); wave = 1.4f }      // (un petit bravo n'écourte jamais une grande fête)
    fun poke() { squashV -= 2.6f; blink = 1f }
    fun look(x: Float, y: Float) { fx = x.coerceIn(-1f, 1f); fy = y.coerceIn(-1f, 1f); fingerFor = 0.25f }

    /** [face] : ce que fait l'enfant, ou null si on ne le voit pas. */
    fun update(dt: Float, face: FloatArray?) {
        time += dt; showLeft -= dt; fingerFor -= dt; wave -= dt
        live += ((if (face != null) 1f else 0f) - live) * k(dt, if (face != null) 0.10f else 0.35f)
        // ---- sa petite vie
        blinkIn -= dt; if (blinkIn < 0f) { blink = 1f; blinkIn = 1.8f + rnd.nextFloat() * 3.2f; if (rnd.nextInt(5) == 0) blinkIn = 0.28f }
        blink = max(0f, blink - dt * 6.5f)
        glanceIn -= dt; if (glanceIn < 0f) { glanceIn = 0.9f + rnd.nextFloat() * 2f; gx = (rnd.nextFloat() - 0.5f) * 1.1f; gy = (rnd.nextFloat() - 0.4f) * 0.6f }
        if (face == null) { idleIn -= dt; if (idleIn < 0f && showLeft <= 0f) show(Funny.entries[rnd.nextInt(Funny.entries.size)], 1.5f) }
        val eyes = if (fingerFor > 0f) fx else gx; val high = if (fingerFor > 0f) fy else gy
        if (showLeft > 0f) {
            showing!!.pose(want); want[FaceMood.LOOK_X] = eyes * 0.3f
            want[FaceMood.ROLL] += 0.05f * sin(time * 7f); if (face != null) for (i in FaceMood.YAW..FaceMood.SIZE) want[i] += face[i] * 0.4f
        } else if (face != null) {
            face.copyInto(want)
            for (i in FaceMood.YAW..FaceMood.ROLL) want[i] = want[i].coerceIn(-0.75f, 0.75f)
            want[FaceMood.PITCH] = want[FaceMood.PITCH].coerceIn(-0.42f, 0.38f)
        } else {
            want.fill(0f); val b = if (blink > 0f) 1f else 0f
            want[FaceMood.BLINK_L] = b; want[FaceMood.BLINK_R] = b
            want[FaceMood.YAW] = eyes * 0.38f; want[FaceMood.PITCH] = -high * 0.26f; want[FaceMood.ROLL] = 0.07f * sin(time * 0.8f)
            want[FaceMood.LOOK_X] = eyes; want[FaceMood.LOOK_Y] = high; want[FaceMood.SMILE] = 0.55f; want[FaceMood.BROW_UP] = if (fingerFor > 0f) 0.5f else 0.1f
            want[FaceMood.OPEN] = if (fingerFor > 0f) 0.28f else 0f
        }
        if (want[FaceMood.TONGUE] > 0.3f) want[FaceMood.OPEN] = max(want[FaceMood.OPEN], 0.36f)
        for (i in cur.indices) {
            val tau = when (i) { FaceMood.YAW, FaceMood.PITCH, FaceMood.ROLL -> 0.085f; FaceMood.X, FaceMood.Y, FaceMood.SIZE -> 0.14f
                FaceMood.BLINK_L, FaceMood.BLINK_R -> 0.030f; FaceMood.OPEN -> 0.045f; else -> 0.075f }
            cur[i] += (want[i] - cur[i]) * k(dt, tau)
        }
        // ---- le corps : il saute, s'écrase, agite les bras quand la bouche s'ouvre grand
        if (hops > 0 && hop <= 0f && presence > 0.8f) { hopV = 3.6f; hops--; squashV += 1.5f }
        if (hop > 0f || hopV > 0f) { hop += hopV * dt; hopV -= 13f * dt; if (hop <= 0f) { hop = 0f; hopV = 0f; squashV -= 2.4f } }
        squashV += ((1f - squash) * 210f - squashV * 13f) * dt; squash = (squash + squashV * dt).coerceIn(0.72f, 1.25f)
        val glee = max(max(0f, cur[FaceMood.OPEN] - 0.25f) * 1.25f, max(cur[FaceMood.BROW_UP] * 0.75f, max(0f, cur[FaceMood.SMILE] - 0.6f)))
        arms += ((if (wave > 0f) 1f else glee.coerceIn(0f, 1f)) - arms) * k(dt, 0.12f)
        val shake = (if (wave > 0f) 0.16f else 0.05f) * arms
        armL = (0.08f + 0.92f * arms + shake * sin(time * 13f)); armR = (0.08f + 0.92f * arms + shake * sin(time * 13f + 1.4f))
        if (abs(spinTo) > 0f || abs(spin) > 0.001f) { spin += (spinTo - spin) * k(dt, 0.16f); if (gone) { spin = 0f; spinTo = 0f } }
        presence += ((if (there) 1f else 0f) - presence) * k(dt, if (there) 0.13f else 0.07f)
        for (i in 0..2) { lagV[i] += ((cur[i] - lag[i]) * 120f - lagV[i] * 11f) * dt; lag[i] += lagV[i] * dt }
        tail = 0.16f * sin(time * (2.2f + 5f * arms)) * (0.6f + arms) - 0.35f * cur[FaceMood.YAW]
    }
    private fun k(dt: Float, tau: Float) = 1f - exp(-dt / tau)

    /** Une pose figée, pour les images des boutons. */
    fun still(f: Funny) { f.pose(cur); live = 0f; presence = 1f; lag.fill(0f); if (f != Funny.SMILE && f != Funny.KISS) cur[FaceMood.LOOK_X] = 0.05f }
}
