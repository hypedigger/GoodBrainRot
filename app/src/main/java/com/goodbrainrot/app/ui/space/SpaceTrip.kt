package com.goodbrainrot.app.ui.space

import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le voyage dans l'espace » : les astres, les étapes et le chemin de la caméra. Aucun dessin ici.
// Tout est dans un seul monde, en nombres à double précision : l'unité est le mètre du jardin, posé au sommet d'une Terre
// de [R] mètres. Les TAILLES des astres sont vraies entre elles ; les distances entre planètes sont raccourcies (à la
// vraie échelle, elles ne seraient que des points). La Lune, elle, est à sa vraie distance : 60 rayons terrestres.
// ===========================================================================

internal class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V3(x * k, y * k, z * k)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val len get() = sqrt(dot(this))
    fun unit(): V3 { val l = len; return if (l < 1e-12) V3(0.0, 1.0, 0.0) else this * (1 / l) }
    fun lerp(o: V3, t: Double) = this + (o - this) * t
    /** Tourne autour de l'axe unité [a]. */
    fun spin(a: V3, t: Double): V3 { val c = cos(t); val s = sin(t); return this * c + a.cross(this) * s + a * (a.dot(this) * (1 - c)) }
}

/** Les astres. [kind] : numéro du dessin ; [radius] en rayons terrestres ; [tilt] : axe, en degrés ; [flat] : aplatissement ; [note] : grave pour les grands, aigu pour les petits. */
internal enum class Orb(val kind: Int, val radius: Double, val tilt: Double, val flat: Double, val note: Double, val nameRes: Int, val sayRes: Int) {
    SUN(0, 109.2, 7.0, 0.0, 130.81, R.string.space_sun, R.string.space_say_sun),
    MERCURY(1, 0.383, 0.0, 0.0, 783.99, R.string.space_mercury, R.string.space_say_mercury),
    VENUS(2, 0.949, 3.0, 0.0, 523.25, R.string.space_venus, R.string.space_say_venus),
    EARTH(3, 1.0, 23.4, 0.0, 440.0, R.string.space_earth, R.string.space_say_earth),
    MOON(4, 0.273, 6.7, 0.0, 880.0, R.string.space_moon, R.string.space_say_moon),
    MARS(5, 0.532, 25.2, 0.0, 659.26, R.string.space_mars, R.string.space_say_mars),
    JUPITER(6, 11.21, 3.1, 0.065, 164.81, R.string.space_jupiter, R.string.space_say_jupiter),
    SATURN(7, 9.45, 26.7, 0.098, 196.0, R.string.space_saturn, R.string.space_say_saturn),
    URANUS(8, 4.01, 97.8, 0.023, 293.66, R.string.space_uranus, R.string.space_say_uranus),
    NEPTUNE(9, 3.88, 28.3, 0.017, 329.63, R.string.space_neptune, R.string.space_say_neptune)
}

/** Les étapes du voyage, dans l'ordre. [fill] : part du petit côté de l'écran que prend l'astre. */
internal enum class Stop(val orb: Orb?, val fill: Double) {
    GARDEN(null, 0.0), EARTH(Orb.EARTH, 0.80), MOON(Orb.MOON, 0.74), SUN(Orb.SUN, 0.80), MERCURY(Orb.MERCURY, 0.62), VENUS(Orb.VENUS, 0.74),
    MARS(Orb.MARS, 0.72), JUPITER(Orb.JUPITER, 0.86), SATURN(Orb.SATURN, 0.44), URANUS(Orb.URANUS, 0.62), NEPTUNE(Orb.NEPTUNE, 0.70), FAMILY(null, 0.0);
    val next: Stop get() = entries[(ordinal + 1) % entries.size]
}

/** Où est la caméra, et comment elle regarde (repère orthonormé). */
internal class Look(val pos: V3, fwd: V3, up: V3) {
    val f = fwd.unit(); val r = f.cross(up).unit(); val u = r.cross(f)
}

internal object SpaceTrip {
    /** Rayon de la Terre de jouet, en mètres du jardin. */
    const val R = 3000.0
    val EARTH_AT = V3(0.0, -R, 0.0)
    private val UP = V3(0.0, 1.0, 0.0)
    /** Le jardin est à 46° nord, 3° est ; le nord est devant lui (-z). */
    const val HOME_LAT = 46.0; const val HOME_LON = 3.0
    val AXIS = V3(0.0, sin(HOME_LAT * PI / 180), -cos(HOME_LAT * PI / 180))
    /** Vers le Soleil, depuis le jardin : un bel après-midi. */
    val TO_SUN = V3(0.42, 0.72, 0.55).unit()
    /** La planche sur laquelle tournent les planètes : sa perpendiculaire. */
    val NORTH = (AXIS - TO_SUN * AXIS.dot(TO_SUN)).unit()

    /** Distance au Soleil (en rayons terrestres, raccourcie) et angle autour de lui, à partir de la Terre. */
    private fun track(o: Orb): Pair<Double, Double> = when (o) {
        Orb.MERCURY -> 900.0 to 0.9; Orb.VENUS -> 1900.0 to -1.1; Orb.EARTH -> 3000.0 to 0.0; Orb.MARS -> 4300.0 to 0.55
        Orb.JUPITER -> 7600.0 to 1.0; Orb.SATURN -> 11500.0 to 0.35; Orb.URANUS -> 16000.0 to -0.25; Orb.NEPTUNE -> 21000.0 to -0.75; else -> 0.0 to 0.0
    }
    val SUN_AT = EARTH_AT + TO_SUN * (3000.0 * R)
    private val SIDE = NORTH.cross(TO_SUN).unit()
    private val places: Array<V3> = Array(Orb.entries.size) { i ->
        when (val o = Orb.entries[i]) {
            Orb.SUN -> SUN_AT; Orb.EARTH -> EARTH_AT
            Orb.MOON -> EARTH_AT + (TO_SUN * 0.50 + SIDE * 0.86 + NORTH * 0.06).unit() * (60.3 * R)
            else -> track(o).let { (d, a) -> SUN_AT - (TO_SUN * cos(a) + SIDE * sin(a)) * (d * R) }
        }
    }

    // ---- la famille au complet, en rang à côté du bord du Soleil, de Mercure à Neptune
    private val ROW = listOf(Orb.MERCURY, Orb.VENUS, Orb.EARTH, Orb.MOON, Orb.MARS, Orb.JUPITER, Orb.SATURN, Orb.URANUS, Orb.NEPTUNE)
    private val gaps = mapOf(Orb.MERCURY to 1.6, Orb.VENUS to 0.9, Orb.EARTH to 0.9, Orb.MOON to 0.35, Orb.MARS to 1.0, Orb.JUPITER to 1.5, Orb.SATURN to 13.0, Orb.URANUS to 13.4, Orb.NEPTUNE to 1.8)
    /** Place de chaque planète le long du rang (0 = bord du Soleil), en rayons terrestres. Écran debout : le rang monte, et les anneaux de Saturne passent à côté. */
    private fun row(tall: Boolean): Map<Orb, Double> { var x = 1.2; val m = HashMap<Orb, Double>(); for (o in ROW) { x += (if (tall && (o == Orb.SATURN || o == Orb.URANUS)) 5.5 else gaps.getValue(o)) + o.radius; m[o] = x; x += o.radius }; return m }
    private val rows = arrayOf(row(false), row(true))
    fun rowAt(o: Orb, tall: Boolean) = rows[if (tall) 1 else 0].getValue(o)
    fun rowLength(tall: Boolean) = rowAt(Orb.NEPTUNE, tall) + Orb.NEPTUNE.radius + 1.5
    private val FAMILY_C = SUN_AT + (NORTH * 0.35 + SIDE).unit() * (26000.0 * R)
    val FAMILY_X = SIDE; val FAMILY_Y = NORTH; val FAMILY_Z = SIDE.cross(NORTH)

    /** Où est [o] ; [family] : 0 sur son chemin autour du Soleil, 1 dans le rang. */
    fun at(o: Orb, family: Double, tall: Boolean = false): V3 {
        val a = places[o.ordinal]; if (family <= 0.0) return a
        val b = FAMILY_C + FAMILY_X * ((if (o == Orb.SUN) -o.radius else rowAt(o, tall)) * R)
        return if (family >= 1.0) b else a.lerp(b, family)
    }

    /** D'où vient la lumière sur [p]. */
    fun sunFrom(p: V3): V3 = (SUN_AT - p).unit()

    /** De quel côté on regarde [s] : depuis l'astre vers la caméra, et le haut de l'image. */
    fun side(s: Stop): Pair<V3, V3> = when (s) {
        Stop.EARTH -> (UP * 0.86 + V3(0.0, 0.0, 1.0) * 0.40 + V3(1.0, 0.0, 0.0) * 0.16).unit() to AXIS
        Stop.MOON -> { val m = (places[Orb.MOON.ordinal] - EARTH_AT).unit(); m.spin(NORTH, 0.17).spin(m.cross(NORTH).unit(), 0.10) to NORTH }
        Stop.SUN -> (TO_SUN * -0.9 + SIDE * 0.35 + NORTH * 0.12).unit() to NORTH
        else -> { val p = places[s.orb!!.ordinal]; val l = sunFrom(p); val t = NORTH.cross(l).unit(); val k = if (s.ordinal % 2 == 0) 1.0 else -1.0
            val high = when (s) { Stop.SATURN -> 0.34; Stop.URANUS -> 0.05; else -> 0.12 }
            (l * 0.70 + t * (0.66 * k) + NORTH * high).unit() to NORTH.spin(l * 0.7 + t * (0.66 * k), if (s == Stop.SATURN) 0.10 * k else 0.0) }
    }

    /**
     * La vue d'une étape. [tanW], [tanH] : demi-largeur et demi-hauteur du champ ; [yaw], [pitch] : l'enfant a tourné
     * autour ; [back] : recul en plus (1 = aucun) ; [pan] : 0..1, promenade le long du rang de la famille.
     */
    fun look(s: Stop, tanW: Double, tanH: Double, yaw: Double = 0.0, pitch: Double = 0.0, back: Double = 1.0, pan: Double = 1.0): Look {
        if (s == Stop.GARDEN) { val k = max(1.0, 0.37 / tanW); val eye = V3(0.0, 1.9 + 0.9 * k, 8.6 * k); return Look(eye, V3(0.2, 1.75, 0.0) - eye, UP) }
        if (s == Stop.FAMILY) {
            // le rang suit le grand côté de l'écran ; on part des petites, on finit par voir tout le monde
            val tall = tanH > tanW; val long = max(tanW, tanH); val cross = min(tanW, tanH); val e = smooth(pan)
            val rowLength = rowLength(tall); val whole = maxOf(rowLength * 1.12 / (2 * long), (if (tall) 23.0 else 13.5) / cross, if (tall) rowLength * 0.80 / long else 0.0); val near = max(5.0 / long, 2.6 / cross)
            val d = exp(ln(near) + (ln(whole) - ln(near)) * e) * back; val x = 5.4 + (rowLength * (if (tall) 0.632 else 0.455) - 5.4) * smooth(min(1.0, e * 1.15))
            val c = FAMILY_C + FAMILY_X * (x * R); val v = FAMILY_Z.spin(FAMILY_Y, yaw * 0.35).spin(FAMILY_X, pitch * 0.35)
            return Look(c + v * (d * R), v * -1.0, if (tall) FAMILY_X else FAMILY_Y)
        }
        val o = s.orb!!; val (v0, up) = side(s); val r = up.cross(v0).unit(); val v = v0.spin(r, -pitch).spin(up, yaw)
        val d = o.radius * R / sin(kotlin.math.atan(s.fill * min(tanW, tanH))) * back
        return Look(places[o.ordinal] + v * d, v * -1.0, up)
    }

    fun smooth(x: Double): Double { val t = x.coerceIn(0.0, 1.0); return t * t * t * (t * (t * 6 - 15) + 10) }
    fun step(a: Double, b: Double, x: Double): Double { val t = ((x - a) / (b - a)).coerceIn(0.0, 1.0); return t * t * (3 - 2 * t) }

    /**
     * Part du trajet faite à l'instant [u] (0..1) : on s'éloigne en accélérant, on arrive en ralentissant, de sorte que les
     * astres grandissent et rapetissent toujours à la même allure, que l'on parte d'un jardin ou d'une planète géante.
     */
    fun along(u: Double, from: Double, to: Double, dist: Double): Double {
        val la = ln(max(1.5, dist / from)) + 0.5; val lb = ln(max(1.5, dist / to)) + 0.5
        val x = -la + (la + lb) * smooth(u) * 0.35 + (la + lb) * step(0.0, 1.0, u) * 0.65
        fun g(q: Double) = 1 / (1 + exp(-q))
        val a = g(-la); val b = g(lb); return ((g(x) - a) / (b - a)).coerceIn(0.0, 1.0)
    }

    /** La caméra entre deux vues, à l'instant [u] (0..1). [va], [vb] : par où l'on s'écarte de chaque astre ; [da], [db] : sa distance au départ et à l'arrivée. */
    fun fly(a: Look, b: Look, u: Double, va: V3, vb: V3, da: Double, db: Double, ground: Boolean): Look {
        if (u <= 0.0) return a; if (u >= 1.0) return b
        val d = (b.pos - a.pos).len; val k = along(u, da, db, d)
        val p = a.pos.lerp(b.pos, k) + (va * (1 - k) + vb * k) * (1.1 * d * k * (1 - k) * (if (ground) 0.25 else 1.0))
        val w = if (ground) { val h = (p - EARTH_AT).len - R; step(ln(7.0), ln(1500.0), ln(max(1.0, h))).let { if (a.pos.len < b.pos.len) it else 1 - it } } else step(0.26, 0.72, u)
        return turn(p, a, b, w)
    }

    /** Tourne le regard de [a] vers [b], par le plus court chemin. */
    private fun turn(p: V3, a: Look, b: Look, w: Double): Look {
        val qa = quat(a); var qb = quat(b); var c = 0.0; for (i in 0..3) c += qa[i] * qb[i]
        if (c < 0) { qb = DoubleArray(4) { -qb[it] }; c = -c }
        val ka: Double; val kb: Double
        if (c > 0.9995) { ka = 1 - w; kb = w } else { val t = acos(min(1.0, c)); ka = sin((1 - w) * t) / sin(t); kb = sin(w * t) / sin(t) }
        val q = DoubleArray(4) { qa[it] * ka + qb[it] * kb }; val n = sqrt(q.sumOf { it * it }); for (i in 0..3) q[i] /= n
        val (x, y, z, s) = q.toList()
        return Look(p, V3(-2 * (x * z + s * y), -2 * (y * z - s * x), -(1 - 2 * (x * x + y * y))), V3(2 * (x * y - s * z), 1 - 2 * (x * x + z * z), 2 * (y * z + s * x)))
    }
    private fun quat(l: Look): DoubleArray {
        val m00 = l.r.x; val m10 = l.r.y; val m20 = l.r.z; val m01 = l.u.x; val m11 = l.u.y; val m21 = l.u.z; val m02 = -l.f.x; val m12 = -l.f.y; val m22 = -l.f.z
        val t = m00 + m11 + m22
        return when {
            t > 0 -> { val s = sqrt(t + 1) * 2; doubleArrayOf((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, s / 4) }
            m00 > m11 && m00 > m22 -> { val s = sqrt(1 + m00 - m11 - m22) * 2; doubleArrayOf(s / 4, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s) }
            m11 > m22 -> { val s = sqrt(1 + m11 - m00 - m22) * 2; doubleArrayOf((m01 + m10) / s, s / 4, (m12 + m21) / s, (m02 - m20) / s) }
            else -> { val s = sqrt(1 + m22 - m00 - m11) * 2; doubleArrayOf((m02 + m20) / s, (m12 + m21) / s, s / 4, (m10 - m01) / s) }
        }
    }

    /** Le même repère, quand l'astre est dans le rang : on le voit bien droit. */
    fun rowFrame(o: Orb, tall: Boolean): Array<V3> { val up = if (tall) FAMILY_X else FAMILY_Y; val v = FAMILY_Z
        val y = up.spin(v, -o.tilt * PI / 180).let { if (o == Orb.SATURN) it.spin(v.cross(up).unit(), -0.22) else it }; val z0 = (v - y * v.dot(y)).unit(); val z = if (o == Orb.EARTH) z0.spin(y, -0.3) else z0; return arrayOf(y.cross(z), y, z) }

    /** Repère de l'astre : lignes = ses axes dans le monde (x, son pôle, z), tourné de [spin] radians. */
    fun frame(o: Orb): Array<V3> {
        if (o == Orb.EARTH) { val z0 = (UP - AXIS * UP.dot(AXIS)).unit(); val z = z0.spin(AXIS, -HOME_LON * PI / 180); return arrayOf(AXIS.cross(z), AXIS, z) }
        if (o == Orb.MOON) { // elle nous montre toujours la même face
            val z = (EARTH_AT - places[o.ordinal]).unit(); val y = (NORTH - z * NORTH.dot(z)).unit(); return arrayOf(y.cross(z), y, z) }
        val s = Stop.entries.firstOrNull { it.orb == o }?.let { side(it).first } ?: SIDE
        // l'axe penche dans le plan de l'image : on voit bien que Saturne est inclinée et qu'Uranus roule
        val y = NORTH.spin((s - NORTH * s.dot(NORTH)).unit(), -o.tilt * PI / 180).let { if (o == Orb.URANUS) (it + s * 0.42).unit() else it }  // (ses anneaux, un peu ouverts)
        val z = (s - y * s.dot(y)).unit(); return arrayOf(y.cross(z), y, z)
    }

    /** Pièces : une seule fois, quand toute la famille a été rencontrée. */
    fun complete(seen: Set<String>) = Orb.entries.all { it.name in seen }
}
