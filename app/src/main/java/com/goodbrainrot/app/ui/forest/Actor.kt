package com.goodbrainrot.app.ui.forest

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Couleurs choisies pour les vêtements (0xRRGGBB) ; null : celles de l'animal. [hat] colore les chapeaux COOK et WIZARD, et la monture des lunettes. [scarfless] : pas d'écharpe du tout. */
internal data class Dress(val scarf: Long? = null, val hat: Long? = null, val scarfless: Boolean = false)

/**
 * Un habitant de la forêt prêt à jouer. On règle où il est et ce qu'il regarde, on lui demande un geste, et [act] fait le reste à chaque
 * image. Il se fabrique hors du fil de rendu : [ForestScene.hire], puis [ForestScene.cast] pour le montrer.
 */
internal class Actor(val look: Buddy, val dress: Dress = Dress(), private val growth: Int = 1, private val fine: Float = 1f, side: Int = 1) {
    /** null tant qu'il se fabrique. */
    @Volatile var beast: Beast? = null
    fun make() = Beast(look, growth, fine, dress)
    val sight = Sight(); val rig = Rig(side).also { it.sight = sight }

    // ---- où il est
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var size = 1f
    var shown = true
    var mood = Mood.CALM
    /** Il montre ce qu'il tient (Buddy.foam), ou a les mains vides. */
    var holds = true
    /** Laisse la scène retoucher la posture après les gestes, juste avant qu'elle soit calculée. */
    var extra: ((Rig, Float) -> Unit)? = null

    // ---- ce qu'il regarde
    private val eyes = FloatArray(3); private var watching = false
    fun lookAt(px: Float, py: Float, pz: Float) { eyes[0] = px; eyes[1] = py; eyes[2] = pz; watching = true }
    fun lookAhead() { watching = false }

    // ---- ce qu'il fait : un geste à la fois, la parole et le rire par-dessus
    internal enum class Do { REST, HOP, WAVE, WOW, SHY, CHEER, HAT, SCARF, HAND, NOPE, SNEAK }
    private var act = Do.REST; private var t = 0f; private var span = 0f; private var speak = 0f; private var giggle = 0f; private var life = (look.kind.ordinal * 1.7f + look.coat)
    val busy get() = act != Do.REST
    /** Geste en cours (0 au début) et son âge. */
    fun play(d: Do, seconds: Float = d.long) { act = d; t = 0f; span = seconds }
    fun stop() { act = Do.REST; speak = 0f; giggle = 0f }
    /** Il parle pendant [seconds] : la gueule s'ouvre par petites syllabes. */
    fun talk(seconds: Float) { speak = seconds }
    /** Il rit pendant [seconds]. */
    fun laugh(seconds: Float) { giggle = seconds }
    fun hop() = play(Do.HOP); fun wave() = play(Do.WAVE); fun startle() = play(Do.WOW)

    /** Une image de sa vie : posture puis squelette. */
    fun act(dt: Float) {
        val r = rig; val b = beast ?: return; life += dt; t += dt; if (t > span) act = Do.REST
        r.rest(life); r.visible = shown; r.x = x; r.y = y; r.z = z; r.yaw = yaw; r.size = size; r.armed = holds; r.mood = mood; r.gazeX = 0.5f * sin(life * 0.7f); r.headTurn = 6f * sin(life * 0.53f); r.leanTo = 2f
        if (!holds) { r.hx = 0.36f; r.hy = 0.44f + 0.02f * sin(life * 2.1f); r.hz = 0.22f; r.ox = 0.36f }
        if (look.kind == Kind.CLOUD) { r.hy -= 0.10f; r.oy -= 0.12f; r.hz += 0.06f; r.oz += 0.06f }      // la laine écarte les bras
        if (watching) { val dx = eyes[0] - x; val dz = eyes[2] - z; var a = Math.toDegrees(atan2(dx, dz).toDouble()).toFloat() - yaw; while (a > 180f) a -= 360f; while (a < -180f) a += 360f
            val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.2f); val up = atan2(eyes[1] - (y + b.a.crown * r.scaleOf(b) * 0.9f), d); r.headTurn = (a * 0.62f).coerceIn(-52f, 52f); r.twistTo = (a * 0.16f).coerceIn(-14f, 14f); r.gazeX = ((a - r.headTurn) / 38f).coerceIn(-1f, 1f); r.headNod = (-Math.toDegrees(up.toDouble()).toFloat() * 0.45f).coerceIn(-22f, 26f); r.gazeY = (up * 1.6f).coerceIn(-0.9f, 0.9f) }
        if (giggle > 0f) { giggle -= dt; r.mood = Mood.LAUGH; r.squashTo = 1f + 0.05f * sin(life * 30f); r.leanTo = -6f; r.headNod = -8f }
        if (speak > 0f) { speak -= dt; r.talk = (0.30f + 0.55f * abs(sin(life * 9.3f)) * (0.55f + 0.45f * sin(life * 3.1f))).coerceAtLeast(0f) * min(1f, speak * 6f); r.headNod += 3f * sin(life * 5.2f); r.oy += 0.10f + 0.07f * sin(life * 3.7f); r.oz += 0.10f; if (r.mood == Mood.CALM) r.mood = Mood.GLAD }
        pose(r, b); extra?.invoke(r, dt); r.solve(b, max(1e-4f, dt))
    }

    private fun pose(r: Rig, b: Beast) {
        val u = (t / max(0.01f, span)).coerceIn(0f, 1f); val on = min(1f, min(t * 6f, (span - t) * 6f)).coerceIn(0f, 1f); val top = b.a.crown
        when (act) {
            Do.REST -> {}
            Do.HOP -> { val a = 0.14f / span; if (u < a) r.squashTo = 0.78f else { val q = ((u - a) / (1f - a)).coerceIn(0f, 1f); r.y += 0.34f * 4f * q * (1f - q); r.squashTo = 1.14f - 0.10f * sin(PI.toFloat() * q); r.tuck = 0.7f * sin(PI.toFloat() * q); r.hy = 0.80f; r.oy = 0.80f }; r.quick = 24f; if (r.mood == Mood.CALM) r.mood = Mood.GLAD }
            Do.WAVE -> { r.ox = 0.50f; r.oy = top * 0.86f + 0.05f * sin(t * 15f); r.oz = 0.18f; r.rollTo = 5f * sin(t * 15f) * on; r.headTilt = 8f; r.mood = Mood.GLAD }
            Do.WOW -> { r.mood = Mood.WOW; r.y += 0.20f * sin(PI.toFloat() * min(1f, t / 0.35f)); r.hy = 0.86f; r.oy = 0.86f; r.hx = 0.56f; r.ox = 0.56f; r.leanTo = -9f; r.quick = 26f }
            Do.SHY -> { r.mood = Mood.GLAD; r.headNod = 16f; r.headTilt = 9f * sin(t * 1.6f); r.gazeY = -0.5f; r.shift = 0.05f * sin(t * 2.4f); r.rollTo = 4f * sin(t * 2.4f); r.hx = 0.12f; r.ox = 0.12f; r.hy = 0.42f; r.oy = 0.42f; r.hz = 0.36f; r.oz = 0.38f; r.armed = false }
            Do.CHEER -> { val q = (t / 0.56f) % 1f; r.y += 0.26f * 4f * q * (1f - q); r.squashTo = if (q < 0.12f || q > 0.9f) 0.84f else 1.08f; r.tuck = 0.6f * sin(PI.toFloat() * q); r.mood = Mood.LAUGH; r.hy = 1.0f; r.oy = 1.0f; r.hx = 0.46f; r.ox = 0.46f; r.hout = 26f; r.quick = 24f }
            // il montre poliment ce qu'il porte
            Do.HAT -> { r.ox = 0.26f; r.oy = top + 0.02f * sin(t * 9f); r.oz = 0.14f; r.headTilt = -7f * on; r.headNod = 5f; r.gazeY = 0.8f; r.mood = Mood.GLAD; r.squashTo = 1.03f }
            Do.SCARF -> { r.ox = 0.10f; r.oy = b.a.ringY(0f) - 0.10f + 0.02f * sin(t * 9f); r.oz = 0.40f; r.headNod = 13f; r.gazeY = -0.9f; r.mood = Mood.GLAD }
            Do.HAND -> { if (holds) { r.hx = 0.40f; r.hy = 0.74f + 0.03f * sin(t * 8f); r.hz = 0.26f; r.ha = 4f + 5f * sin(t * 8f); r.hout = 10f; r.gazeX = 0.8f * r.hs; r.headTurn = 14f * r.hs } else { r.hx = 0.46f; r.ox = 0.46f; r.hy = 0.62f; r.oy = 0.62f; r.hz = 0.34f; r.oz = 0.34f; r.headTilt = 8f }; r.mood = Mood.GLAD }
            Do.NOPE -> { r.headTurn = 24f * sin(t * 9f) * on; r.mood = Mood.GLAD; r.hx = 0.46f; r.ox = 0.46f; r.hy = 0.60f; r.oy = 0.60f; r.hz = 0.30f; r.oz = 0.30f }
            Do.SNEAK -> { r.crouch = 0.10f; r.leanTo = 14f; r.stepL = max(0f, sin(t * 9f)) * 0.7f; r.stepR = max(0f, -sin(t * 9f)) * 0.7f; r.hy = 0.62f; r.oy = 0.62f; r.hz = 0.40f; r.oz = 0.40f; r.hx = 0.20f; r.ox = 0.20f; r.rollTo = 4f * sin(t * 9f); r.gazeX = sin(t * 3f) }
        }
    }
    private val Do.long get() = when (this) { Do.HOP -> 0.75f; Do.WAVE -> 1.5f; Do.WOW -> 1.1f; Do.SHY -> 2.6f; Do.CHEER -> 3f; Do.REST -> 0f; else -> 1.8f }
}
