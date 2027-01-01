package com.goodbrainrot.app.ui.sling

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

// ===========================================================================
// Le lance-pastèque — ce qui bouge avant le tir : chariots à roues, étagères qui glissent, cachettes d'où l'on surgit, balançoires.
//
// Un support mobile est un corps du moteur dont la vitesse est imposée ([Phys.move]) ; il ne fait que se déplacer, jamais tourner. La
// tour endormie voyage avec lui d'un bloc : elle ne peut pas tomber toute seule. Dès qu'un choc la réveille, le support freine (la balançoire,
// elle, revient à la verticale), les cubes finissent leur chute, puis il repart tout doucement avec ce qui reste.
// ===========================================================================

/**
 * Un support : son dessus est en ([x], [y], [z]) au milieu de sa course, [w] × [d]. Il s'écarte de [reach] de part et d'autre, en
 * [period] secondes aller et retour ; [dir] : de quel côté il part ; [start] : où il attend (-1..1). [rope] : longueur des cordes d'une balançoire,
 * [frame] : demi-largeur de son portique (0 : elle pend à celui d'une autre). Il porte les cubes [first] à [first] + [count].
 */
internal class Ride(
    val kind: Int, val x: Float, val y: Float, val z: Float, val w: Float, val d: Float, val reach: Float, val period: Float, val dir: Float,
    val start: Float, val rope: Float, val frame: Float, val first: Int, val count: Int
) {
    companion object {
        const val ROLL = 0; const val SLIDE = 1; const val LIFT = 2; const val SWING = 3
        const val WHEEL = 0.46f          // rayon des roues d'un chariot
        const val BOARD = 0.22f          // épaisseur d'une planche
        const val BEAM = 0.17f           // demi-épaisseur d'un poteau
    }
    /** Demi-largeur du trajet, depuis le milieu du décor. */
    val span: Float get() = max(frame + BEAM, abs(x) + w / 2 + (if (kind == LIFT) 0f else reach))
    /** Hauteur de la poutre d'où pendent les cordes. */
    val beamY: Float get() = y + rope
    val top: Float get() = if (kind == SWING) beamY + 2 * BEAM else y
    /** Épaisseur du corps qui porte : le coffre d'une cachette descend toujours sous le sol. */
    val thick: Float get() = when (kind) { ROLL -> y - 0.05f; LIFT -> y + reach + 0.3f; else -> BOARD }

    /** Ce qui ne bouge pas : portique, rail et ses pieds. Centre puis demi-côtés, par six. */
    val fixed: FloatArray = when {
        kind == SWING && frame > 0f -> floatArrayOf(-frame, beamY / 2, z, BEAM, beamY / 2, BEAM, frame, beamY / 2, z, BEAM, beamY / 2, BEAM, 0f, beamY + BEAM, z, frame + 0.45f, BEAM, BEAM)
        kind == SLIDE -> { val h = y - BOARD - 0.20f; val l = w / 2 + reach; val p = l - 0.5f
            floatArrayOf(x, h - 0.11f, z, l, 0.11f, 0.16f, x - p, (h - 0.22f) / 2, z, BEAM, (h - 0.22f) / 2, BEAM, x + p, (h - 0.22f) / 2, z, BEAM, (h - 0.22f) / 2, BEAM) }
        else -> FloatArray(0)
    }
    val omega = 2f * PI.toFloat() / period
    /** Ce que pèse le support quand un fruit le bouscule. */
    val mass: Float get() = when (kind) { ROLL -> 16f; SLIDE -> 14f; SWING -> 9f; else -> 1e6f }

    /** Écart au milieu quand le va-et-vient en est à [q] (-1..1) ; [side] : ce que la balançoire a pris vers le fond. */
    fun dx(q: Float): Float = if (kind == LIFT) 0f else q * reach
    fun dy(q: Float, side: Float): Float = when (kind) {
        LIFT -> { val t = (q * 0.75f + 0.5f).coerceIn(0f, 1f); (t * t * (3f - 2f * t) * 2f - 1f) * reach }      // il s'attarde en haut et en bas
        SWING -> { val a = q * reach; rope - sqrt(max(rope * rope - a * a - side * side, 0.01f)) }
        else -> 0f
    }
}

/** Les supports mobiles d'une partie. */
internal class Rides {
    companion object { const val MAX = 4; private const val DT = Phys.DT; private const val SKID = 0.6f }
    var n = 0; private set
    private var list: List<Ride> = emptyList()
    val body = IntArray(MAX)
    /** Va-et-vient (-1..1) et sa vitesse ; écart vers le fond et sa vitesse. */
    private val q = FloatArray(MAX); private val u = FloatArray(MAX); private val s = FloatArray(MAX); private val v = FloatArray(MAX)

    fun copyFrom(o: Rides) { n = o.n; list = o.list; o.body.copyInto(body); o.q.copyInto(q); o.u.copyInto(u); o.s.copyInto(s); o.v.copyInto(v) }

    /** Après les cubes : un corps par support, puis ce qui est fixe ; [prop] note chaque numéro. */
    fun load(rides: List<Ride>, p: Phys, prop: (Int) -> Unit) {
        list = rides; n = minOf(rides.size, MAX)
        for (k in 0 until n) {
            val r = rides[k]; q[k] = r.start; u[k] = 0f; s[k] = 0f; v[k] = 0f
            val b = p.box(r.x + r.dx(q[k]), r.y + r.dy(q[k], 0f) - r.thick / 2, r.z, r.w / 2, r.thick / 2, r.d / 2, 0f)
            body[k] = b; p.friction[b] = 0.9f; p.bounce[b] = 0.05f; prop(b)
        }
        for (k in 0 until n) { val f = rides[k].fixed; for (i in f.indices step 6) { val b = p.box(f[i], f[i + 1], f[i + 2], f[i + 3], f[i + 4], f[i + 5], 0f); p.friction[b] = 0.5f; prop(b) } }
    }

    fun ofBody(b: Int): Int { for (k in 0 until n) if (body[k] == b) return k; return -1 }
    fun ofBlock(i: Int): Int { for (k in 0 until n) if (i >= list[k].first && i < list[k].first + list[k].count) return k; return -1 }

    /** Un choc pousse le support [k] : [x], [z] = élan reçu (masse × vitesse). */
    fun kick(k: Int, x: Float, z: Float) {
        val r = list[k]; if (r.kind == Ride.LIFT) return
        u[k] = (u[k] + x / r.mass / r.reach).coerceIn(-2.4f / r.reach, 2.4f / r.reach)
        if (r.kind != Ride.SLIDE) v[k] = (v[k] + z / r.mass).coerceIn(-3.2f, 3.2f)
    }

    /** Avant le pas du moteur. [go] : on joue ; [x0] à [z0] : place de chaque cube, qui suit son support. */
    fun drive(p: Phys, go: Boolean, fallen: BooleanArray, x0: FloatArray, y0: FloatArray, z0: FloatArray) {
        for (k in 0 until n) {
            val r = list[k]; val b = body[k]; val w = r.omega
            var live = false; var busy = false
            p.survey(b)
            for (i in r.first until r.first + r.count) if (p.alive[i] && !fallen[i]) { live = true; if (p.awake[i] || p.stuck(i)) busy = true }
            if (go && live && !busy) {
                // un balancement qui s'installe peu à peu, puis garde son ampleur
                val e = q[k] * q[k] + u[k] * u[k] / (w * w)
                u[k] += (-w * w * q[k] + (if (e < 0.02f) r.dir * w * 0.5f else 0.9f * (1f - e) * u[k])) * DT
            } else if (r.kind == Ride.SWING) u[k] += (-w * w * q[k] - (if (live) 2.4f else 0.7f) * u[k]) * DT
            else if (r.kind == Ride.LIFT && !live && go) u[k] += (-w * w * (q[k] + 0.9f) - 2f * w * u[k]) * DT       // plus personne : la cachette se referme
            else { u[k] -= u[k] * 4f * DT; if (abs(u[k]) < 0.004f) u[k] = 0f }
            q[k] += u[k] * DT
            val far = 1.35f; if (abs(q[k]) > far) { q[k] = if (q[k] > 0f) far else -far; u[k] = 0f }
            // vers le fond : la balançoire oscille et s'amortit, le chariot dérape un peu et reste là
            if (r.kind == Ride.SWING) { v[k] += (-w * w * s[k] - 1.3f * v[k]) * DT; s[k] = (s[k] + v[k] * DT).coerceIn(-1.5f, 1.5f); if (abs(v[k]) + abs(s[k]) < 0.004f) { v[k] = 0f; s[k] = 0f } }
            else if (v[k] != 0f) {
                val f = 9f * DT; v[k] = if (abs(v[k]) <= f) 0f else if (v[k] > 0f) v[k] - f else v[k] + f
                s[k] += v[k] * DT; if (abs(s[k]) > SKID) { s[k] = if (s[k] > 0f) SKID else -SKID; v[k] = 0f }
            }
            var mx = r.x + r.dx(q[k]) - p.px[b]; var my = r.y + r.dy(q[k], s[k]) - r.thick / 2 - p.py[b]; var mz = r.z + s[k] - p.pz[b]
            if (abs(mx) + abs(my) + abs(mz) < 2e-5f) { mx = 0f; my = 0f; mz = 0f }
            p.move(b, mx / DT, my / DT, mz / DT)
            for (i in r.first until r.first + r.count) { x0[i] += mx; y0[i] += my; z0[i] += mz }
        }
    }

    /** Ce que le support [k] roule, en unités par seconde (0 : il ne roule pas) : pour l'oreille. */
    fun rolling(k: Int, p: Phys): Float = if (list[k].kind == Ride.ROLL || list[k].kind == Ride.SLIDE) abs(p.vx[body[k]]) else 0f
}
