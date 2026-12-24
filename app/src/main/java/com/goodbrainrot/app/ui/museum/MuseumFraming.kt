package com.goodbrainrot.app.ui.museum

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Le contour d'un animal : pour chaque os, les points de peau les plus avancés dans toutes les directions (bouts d'oreilles, de cornes,
 * d'ailes, de queue). Quelques centaines de points suffisent pour savoir, à chaque image, quelle place il prend vraiment.
 */
internal class Outline(private val m: Model) {
    private val at: IntArray
    val size: Int get() = at.size
    init {
        val dirs = ArrayList<FloatArray>(); for (x in -1..1) for (y in -1..1) for (z in -1..1) if (x != 0 || y != 0 || z != 0) dirs += floatArrayOf(x.toFloat(), y.toFloat(), z.toFloat())
        val best = FloatArray(m.nb * dirs.size) { -1e9f }; val who = IntArray(best.size) { -1 }
        for (v in 0 until m.nv) { var b = 0; var w = -1; for (k in 0..3) { val q = m.weight(v, k); if (q > w) { w = q; b = m.boneOf(v, k) } }
            val x = m.at(v, 0); val y = m.at(v, 1); val z = m.at(v, 2)
            for ((i, d) in dirs.withIndex()) { val s = x * d[0] + y * d[1] + z * d[2]; val o = b * dirs.size + i; if (s > best[o]) { best[o] = s; who[o] = v } } }
        at = who.filter { it >= 0 }.distinct().toIntArray()
    }
    /** Les points dans la pose du moment, dans le monde. */
    fun pose(r: Rig, o: FloatArray) { for (i in at.indices) skin(m, r, at[i], o, i * 3) }
    companion object {
        /** Un point de peau emporté par ses quatre os. */
        fun skin(m: Model, r: Rig, v: Int, o: FloatArray, oi: Int) {
            val x = m.at(v, 0); val y = m.at(v, 1); val z = m.at(v, 2); var sum = 0f; o[oi] = 0f; o[oi + 1] = 0f; o[oi + 2] = 0f
            for (k in 0..3) { val w = m.weight(v, k); if (w == 0) continue; sum += w; val g = m.boneOf(v, k) * 12; for (j in 0..2) o[oi + j] += w * (r.world[g + j * 4] * x + r.world[g + j * 4 + 1] * y + r.world[g + j * 4 + 2] * z + r.world[g + j * 4 + 3]) }
            for (j in 0..2) o[oi + j] /= max(sum, 1f)
        }
    }
}

/**
 * La place vraiment libre à l'écran : ni la plaque du nom, ni les boutons, ni les portraits. En fractions de l'écran, depuis le coin
 * en haut à gauche. Couché, la plaque prend le coin gauche et l'animal tout le reste de la hauteur ; debout, il passe dessous.
 */
internal class Room(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    companion object {
        const val GAP = 0.025f
        /** Largeur de la plaque (en dp) quand elle est dans le coin gauche, et où elle commence. */
        const val PLAQUE_AT = 64f
        fun plaque(wide: Float) = max(wide * 0.36f - PLAQUE_AT, 210f)
        /** [at] : bord gauche de la plaque ; [plaque] : son bas ; [low] : haut de la rangée du bas ; [w] et [h] : l'écran. Tout dans la même unité. */
        fun of(w: Float, h: Float, land: Boolean, at: Float, plaque: Float, low: Float, dp: Float): Room =
            if (land) Room((at + plaque(w / dp) * dp) / w + 0.01f, 0.05f, 0.955f, low / h - GAP)
            else Room(0.04f, plaque / h + GAP, 0.96f, low / h - GAP)
    }
}

/**
 * Le cadreur : à chaque image, il projette le contour de l'animal et trouve le recul exact qui le fait tenir dans la place libre, quel
 * que soit l'angle ou le geste. Il recule vite (rien ne doit passer sous la plaque) et se rapproche doucement (l'image ne pompe pas).
 */
internal class Shot(private val life: Life, model: Model) {
    private val out = Outline(model); private val p = FloatArray(out.size * 3)
    val eye = FloatArray(3); val aim = FloatArray(3)
    /** Le centre de la place libre, en décalage de l'image (à donner à la projection), et le recul. */
    var offX = 0f; private set; var offY = 0f; private set; var far = 1f; private set
    private var hw = 0f; private var hh = 0f; private var dist = -1f; private var cx = 0f; private var cy = 0f; private var age = 0f

    /** [yaw] dans le monde ; [wide] et [tall] : demi-ouvertures de l'image ; [zoom] : 1 = en entier, moins = de plus près. */
    fun step(dt: Float, room: Room, yaw: Float, pitch: Float, zoom: Float, wide: Float, tall: Float, floor: Float) {
        val first = dist < 0f; val soft = if (first) 1f else 1f - exp(-4f * dt); age += dt
        // la place libre change quand la plaque s'agrandit : on y va sans à-coup
        val mx = room.left + room.right - 1f; val my = 1f - room.top - room.bottom
        offX += (-mx - offX) * soft; offY += (-my - offY) * soft; hw += (room.right - room.left - hw) * soft; hh += (room.bottom - room.top - hh) * soft
        val sp = sin(pitch); val cp = cos(pitch); val sq = sin(yaw); val cq = cos(yaw); val a = life.centre; out.pose(life.rig, p)
        val w = hw * wide * 0.97f; val h = hh * tall * 0.97f; var r0 = -1e9f; var l0 = 1e9f; var t0 = -1e9f; var b0 = 1e9f; var z0 = -1e9f
        for (i in 0 until out.size) {
            val x = p[i * 3] - a[0]; val y = p[i * 3 + 1] - a[1]; val z = p[i * 3 + 2] - a[2]; val u = x * cq - z * sq; val v = -x * sp * sq + y * cp - z * sp * cq; val n = x * cp * sq + y * sp + z * cp * cq
            r0 = max(r0, u + w * n); l0 = min(l0, u - w * n); t0 = max(t0, v + h * n); b0 = min(b0, v - h * n); z0 = max(z0, n)
        }
        val need = max(max((r0 - l0) / (2f * w), (t0 - b0) / (2f * h)), z0 * 1.15f)
        dist = if (first) need * 1.3f else dist + (need - dist) * (1f - exp(-(if (need > dist) 9f else if (age < 3f) 1.8f else 0.5f) * dt)); dist = max(dist, need * 0.99f)
        // une fois le recul choisi, il reste un peu de jeu : au milieu en largeur, un peu plus bas que le milieu en hauteur
        val x1 = r0 - w * dist; val x2 = l0 + w * dist; val y1 = t0 - h * dist; val y2 = b0 + h * dist; val gx = (x1 + x2) / 2f; val gy = y1 + (y2 - y1) * 0.66f
        cx += (gx - cx) * soft; cy += (gy - cy) * soft; cx = if (x1 < x2) cx.coerceIn(x1, x2) else gx; cy = if (y1 < y2) cy.coerceIn(y1, y2) else (y1 + y2) / 2f
        // de près, on regarde la tête
        far = dist * zoom; val k = ((1f - zoom) / 0.6f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) } * 0.9f
        val hx = life.headAt[0] - a[0]; val hy = life.headAt[1] - a[1]; val hz = life.headAt[2] - a[2]; val ex = cx + (hx * cq - hz * sq - cx) * k; val ey = cy + (-hx * sp * sq + hy * cp - hz * sp * cq - cy) * k
        eye[0] = a[0] + ex * cq - ey * sp * sq + far * cp * sq; eye[1] = a[1] + ey * cp + far * sp; eye[2] = a[2] - ex * sq - ey * sp * cq + far * cp * cq
        if (eye[1] < floor) eye[1] = floor
        aim[0] = eye[0] - cp * sq; aim[1] = eye[1] - sp; aim[2] = eye[2] - cp * cq
    }
}
