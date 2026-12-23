package com.goodbrainrot.app.ui.popup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le livre animé — géométrie, sans rien d'Android (vérifiée par PopMathTest).
//
// Repère : la reliure suit l'axe z (vers l'enfant), la page de droite va vers +x, celle de gauche vers -x, y monte.
// Une page mesure 1 de large et 2 * [PAGE_Z] de haut. Un angle de page va de 0 (à plat à droite) à PI (à plat à gauche).
// ===========================================================================

internal const val PIF = PI.toFloat()
internal const val PAGE_Z = 0.64f
/** Épaisseur d'une feuille de carton, d'une couverture. */
internal const val LEAF_T = 0.0085f
internal const val COVER_T = 0.028f

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun clamp01(x: Float) = if (x < 0f) 0f else if (x > 1f) 1f else x
internal fun smooth(a: Float, b: Float, x: Float): Float { val t = clamp01((x - a) / (b - a)); return t * t * (3f - 2f * t) }

/** Matrices 4x4 rangées par colonnes, comme OpenGL. */
internal object M4 {
    fun identity(m: FloatArray) { m.fill(0f); m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f }
    fun mul(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (c in 0..3) for (r in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + r] * b[c * 4 + k]
            out[c * 4 + r] = s
        }
    }
    /** Translation, rotations (degrés, ordre y puis x puis z), échelles. */
    fun trs(m: FloatArray, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, sx: Float, sy: Float, sz: Float) {
        val k = PIF / 180f
        val cx = cos(rx * k); val s1 = sin(rx * k); val cy = cos(ry * k); val s2 = sin(ry * k); val cz = cos(rz * k); val s3 = sin(rz * k)
        m[0] = (cy * cz + s2 * s1 * s3) * sx; m[1] = cx * s3 * sx; m[2] = (-s2 * cz + cy * s1 * s3) * sx; m[3] = 0f
        m[4] = (-cy * s3 + s2 * s1 * cz) * sy; m[5] = cx * cz * sy; m[6] = (s2 * s3 + cy * s1 * cz) * sy; m[7] = 0f
        m[8] = s2 * cx * sz; m[9] = -s1 * sz; m[10] = cy * cx * sz; m[11] = 0f
        m[12] = x; m[13] = y; m[14] = z; m[15] = 1f
    }
    fun point(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12]
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13]
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14]
    }
    fun perspective(m: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / kotlin.math.tan(fovDeg * PIF / 360f)
        m.fill(0f)
        m[0] = f / aspect; m[5] = f; m[10] = (far + near) / (near - far); m[11] = -1f; m[14] = 2f * far * near / (near - far)
    }
    fun ortho(m: FloatArray, hw: Float, hh: Float, near: Float, far: Float) {
        m.fill(0f)
        m[0] = 1f / hw; m[5] = 1f / hh; m[10] = -2f / (far - near); m[14] = -(far + near) / (far - near); m[15] = 1f
    }
    fun lookAt(m: FloatArray, ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float) {
        var bx = ex - tx; var by = ey - ty; var bz = ez - tz
        val bl = sqrt(bx * bx + by * by + bz * bz); bx /= bl; by /= bl; bz /= bl
        var rx = bz; var rz = -bx; val rl = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f); rx /= rl; rz /= rl
        val ux = by * rz; val uy = bz * rx - bx * rz; val uz = -by * rx
        m[0] = rx; m[4] = 0f; m[8] = rz; m[12] = -(rx * ex + rz * ez)
        m[1] = ux; m[5] = uy; m[9] = uz; m[13] = -(ux * ex + uy * ey + uz * ez)
        m[2] = bx; m[6] = by; m[10] = bz; m[14] = -(bx * ex + by * ey + bz * ez)
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
    }
    fun invert(out: FloatArray, m: FloatArray): Boolean {
        val a = FloatArray(32)
        for (r in 0..3) { for (c in 0..3) a[r * 8 + c] = m[c * 4 + r]; a[r * 8 + 4 + r] = 1f }
        for (i in 0..3) {
            var p = i
            for (r in i + 1..3) if (abs(a[r * 8 + i]) > abs(a[p * 8 + i])) p = r
            if (abs(a[p * 8 + i]) < 1e-9f) return false
            if (p != i) for (c in 0..7) { val t = a[i * 8 + c]; a[i * 8 + c] = a[p * 8 + c]; a[p * 8 + c] = t }
            val d = 1f / a[i * 8 + i]
            for (c in 0..7) a[i * 8 + c] *= d
            for (r in 0..3) if (r != i) { val f = a[r * 8 + i]; if (f != 0f) for (c in 0..7) a[r * 8 + c] -= f * a[i * 8 + c] }
        }
        for (r in 0..3) for (c in 0..3) out[c * 4 + r] = a[r * 8 + 4 + c]
        return true
    }
}

/**
 * Une feuille accrochée à la reliure, qui se courbe. Sa coupe est une ligne de longueur 1 ; en chaque point, son angle va de
 * la position « à plat à droite » à la position « à plat à gauche » selon une avance propre à ce point : le bord tenu par le
 * doigt passe devant ([lead] > 0), ou traîne derrière quand la feuille retombe ([lead] < 0). Comme tous les angles restent
 * entre les deux positions de repos, la feuille ne traverse jamais le livre.
 */
internal class Sheet {
    /** Avancement 0 (à droite) .. 1 (à gauche), courbure -1..1, torsion (un coin devant l'autre) -1..1. */
    var t = 0f; var lead = 0f; var twist = 0f
    /** Hauteur de la charnière, pentes de repos des deux côtés. */
    var y0 = 0f; var slopeR = 0f; var slopeL = 0f
    /** Couverture : rigide, sans creux près de la reliure. */
    var stiff = false

    /** Angle de la feuille à la distance [s] de la reliure (0..1), à la hauteur de page [z]. */
    fun angle(s: Float, z: Float): Float {
        val e: Float
        if (stiff) e = clamp01(t) else {
            val sp = MAX_BEND * abs(lead) * (1f + twist * z / PAGE_Z * 0.45f)
            e = clamp01(t * (1f + sp) - sp * (if (lead >= 0f) 1f - s else s))
        }
        val g = if (stiff) 0f else gutter(s)
        return lerp(slopeR + g, PIF - slopeL - g, e)
    }

    /** Point de la feuille : [out] = x, y, puis l'angle local. */
    fun point(s: Float, z: Float, out: FloatArray) {
        var x = 0f; var y = y0
        val n = STEPS; val h = s / n
        for (i in 0 until n) { val a = angle((i + 0.5f) * h, z); x += cos(a) * h; y += sin(a) * h }
        out[0] = x; out[1] = y; out[2] = angle(s, z)
    }

    companion object {
        const val MAX_BEND = 0.62f
        private const val STEPS = 14
        /** Près de la reliure, une page monte un peu avant de s'étaler. */
        fun gutter(s: Float): Float = if (s >= 0.2f) 0f else { val k = 1f - s / 0.2f; 0.42f * k * k }
        /** Hauteur gagnée par ce bombement. */
        val GUTTER_RISE: Float = run { var y = 0f; for (i in 0 until 40) y += sin(gutter((i + 0.5f) / 40f)) / 40f; y }
    }
}

/**
 * La page qu'on tourne : elle suit le doigt, prend de l'élan, retombe du bon côté quand on la lâche, et se rattrape au vol.
 * Tout est continu : ni la position ni la courbure ne sautent jamais.
 */
internal class Turner {
    var t = 0f; private set
    var v = 0f; private set
    var lead = 0f; private set
    var twist = 0f; private set
    /** Vrai tant qu'une feuille est en l'air. */
    var active = false; private set
    var held = false; private set
    /** 1 = allure normale ; plus petit = plus lent (histoire du soir). */
    var pace = 1f
    private var target = 0f
    private var side = 1f            // de quel côté la feuille a été prise : +1 à droite, -1 à gauche
    private var wantTwist = 0f
    private var push = 0f            // page tournée toute seule : le doigt invisible qui la soulève
    private var goal = -1            // -1 : selon l'élan ; 0 ou 1 : côté voulu

    /** Prend la feuille : [from] = 0 (elle est à droite) ou 1 (à gauche) ; [z] = -1..1, le coin le plus proche du doigt. */
    fun grab(from: Int, z: Float) {
        if (!active) { t = from.toFloat(); v = 0f; lead = 0f; side = if (from == 0) 1f else -1f }
        active = true; held = true; target = t; wantTwist = z.coerceIn(-1f, 1f); push = 0f; goal = -1
    }
    /** Où le doigt voudrait la feuille. */
    fun pull(to: Float) { target = clamp01(to) }
    /** La lâche ; [flick] : élan du doigt, en feuilles par seconde. */
    fun release(flick: Float) {
        if (!held) return
        held = false
        v = (v * 0.4f + flick * 0.6f).coerceIn(-4.5f, 4.5f)
        goal = if (abs(v) > 0.55f) (if (v > 0f) 1 else 0) else if (t > 0.5f) 1 else 0
    }
    /** Tourne la page toute seule vers [to] (0 ou 1). */
    fun auto(to: Int) {
        if (active && !held) { goal = to; push = 0.12f; return }
        if (!active) { t = 1f - to; v = 0f; lead = 0f }
        side = if (to == 1) 1f else -1f
        active = true; held = false; goal = to; push = 0.34f; wantTwist = 0.7f
    }

    /** Avance de [dt] secondes ; renvoie 0 ou 1 quand la feuille vient de se poser de ce côté, sinon -1. */
    fun step(dt: Float): Int {
        if (!active || dt <= 0f) return -1
        var landed = -1
        var left = dt
        while (left > 0f) { val h = min(left, 1f / 120f); left -= h; if (landed < 0) landed = sub(h) }
        return landed
    }

    private fun sub(h: Float): Int {
        val wantLead: Float
        if (held) {
            // ressort raide et bien amorti : collé au doigt, sans trembler
            val w = 34f
            v += (w * w * (target - t) - 2f * w * v) * h
            t += v * h
            if (t < 0f) { t = 0f; v = max(0f, v) }; if (t > 1f) { t = 1f; v = min(0f, v) }
            // le bord tiré passe devant ; quand le doigt s'arrête en l'air, la feuille se détend
            wantLead = (side * 0.55f + v * 0.35f).coerceIn(-1f, 1f)
        } else {
            val dir = if (goal == 1) 1f else -1f
            val p = pace
            if (push > 0f) { push -= h * p; v += dir * 5.4f * p * p * h; wantLead = dir * 0.95f }
            else {
                // la pesanteur l'emporte dès qu'elle penche du bon côté ; l'air la freine
                val lean = -cos(t * PIF) * dir              // -1 au départ, 0 debout, 1 à l'arrivée
                v += dir * (2.3f + 4.6f * max(0f, lean)) * p * p * h
                v -= v * 1.5f * p * h
                wantLead = (-v * 0.42f / p).coerceIn(-1f, 1f)
            }
            v = v.coerceIn(-3.2f, 3.2f)
            t += v * h
            if ((dir > 0f && t >= 1f) || (dir < 0f && t <= 0f)) {
                t = if (dir > 0f) 1f else 0f; v = 0f; lead = 0f; twist = 0f; active = false
                return goal
            }
            t = clamp01(t)
        }
        val k = 1f - kotlin.math.exp(-h * (if (held) 11f else 8f * pace))
        lead += (wantLead - lead) * k
        twist += (wantTwist - twist) * k
        return -1
    }
}

/** Hauteurs du livre selon le nombre de feuilles de chaque côté. [n] = nombre de feuilles, couvertures comprises. */
internal class BookLevels(val n: Int) {
    /** Dessus de la pile de droite / de gauche quand [i] feuilles sont passées à gauche (la première est la couverture). */
    fun right(i: Float): Float = stack(n - i)
    fun left(i: Float): Float = stack(i)
    private fun stack(k: Float): Float = if (k <= 0f) 0f else min(k, 1f) * COVER_T + max(0f, k - 1f) * LEAF_T
    /** Hauteur de la charnière des pages ; livre fermé, tout en haut de la pile. */
    fun spine(i: Float): Float {
        val r = right(i); val l = left(i)
        val mid = (r + l) * 0.5f
        val shut = max(1f - i, i - (n - 1f)).coerceIn(0f, 1f)
        return lerp(mid, max(r, l), shut)
    }
    /** Pente de repos : le bord de la page touche le dessus de sa pile. */
    fun slopeR(i: Float): Float = slope(right(i) - spine(i))
    fun slopeL(i: Float): Float = slope(left(i) - spine(i))
    private fun slope(dy: Float) = atan((dy - Sheet.GUTTER_RISE * 0.4f).coerceIn(-0.2f, 0.2f))
}

/**
 * Inclinaison (radians) d'une pièce dressée à cheval sur la reliure, quand les pages font un angle d'ouverture [open]
 * (0..PI). C'est la géométrie du vrai pli en V : les lignes de colle font un angle [alpha] avec la reliure, et le pli central
 * leur reste perpendiculaire. À plat contre la page quand le livre est fermé, debout quand il est grand ouvert.
 */
internal fun vFoldTilt(open: Float, alpha: Float): Float =
    if (open <= 0.001f) PIF / 2f else kotlin.math.atan2(kotlin.math.tan(alpha) * cos(open / 2f), sin(open / 2f).coerceAtLeast(0.02f))

/** Ouverture utile d'une pièce collée sur une seule page : elle ne se dresse que quand l'autre page lui laisse la place. */
internal fun standRise(open: Float, delay: Float): Float = smooth(0.34f + delay * 0.22f, 0.80f + delay * 0.18f, open / PIF)
