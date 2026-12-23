package com.goodbrainrot.app.ui.matter

import android.opengl.Matrix
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** La caméra : elle cadre la boîte dans la place laissée par les boutons, et retrouve le point du bac sous un doigt. */
internal class MatterCam {
    val vp = FloatArray(16); private val inv = FloatArray(16)
    val eye = FloatArray(3); val right = FloatArray(3); val up = FloatArray(3)
    /** Sens « vers le fond » au sol (x, z). */
    val away = FloatArray(2)
    val sun = FloatArray(3); val sunR = FloatArray(3); val sunU = FloatArray(3)
    private val view = FloatArray(16); private val proj = FloatArray(16); private val a = FloatArray(16); private val b = FloatArray(16)
    private val p = FloatArray(4); private val q = FloatArray(4)

    /** [region] : gauche, haut, droite, bas de la place libre, en pixels d'un écran [w] x [h]. */
    fun fit(w: Float, h: Float, region: FloatArray, zoom: Float = 1f) {
        val land = w > h
        // couché, on regarde le bac par son grand côté
        val fx = if (land) -1f else 0f; val fz = if (land) 0f else -1f
        away[0] = fx; away[1] = fz
        var best = -1f; var pitch = 50f
        var t = if (land) 40f else 46f
        while (t <= 58f) { val s = place(t, fx, fz, w, h, region, zoom); val v = s * (1f - (t - 46f) * 0.004f); if (v > best) { best = v; pitch = t }; t += 2f }
        place(pitch, fx, fz, w, h, region, zoom)
        Matrix.invertM(inv, 0, vp, 0)
        // la lumière vient du fond, à gauche de l'écran, où qu'on soit placé
        val rx = -fz; val rz = fx
        val sx = -rx * 0.62f + fx * 0.46f; val sz = -rz * 0.62f + fz * 0.46f; val l = 1f / kotlin.math.sqrt(sx * sx + sz * sz + 0.62f * 0.62f)
        sun[0] = sx * l; sun[1] = 0.62f * l; sun[2] = sz * l
        val m = 1f / kotlin.math.sqrt(sun[0] * sun[0] + sun[2] * sun[2]); sunR[0] = sun[2] * m; sunR[1] = 0f; sunR[2] = -sun[0] * m
        sunU[0] = sun[1] * sunR[2]; sunU[1] = sun[2] * sunR[0] - sun[0] * sunR[2]; sunU[2] = -sun[1] * sunR[0]
    }

    /** Place l'œil à cette hauteur ; renvoie la surface du bac à l'écran. */
    private fun place(deg: Float, fx: Float, fz: Float, w: Float, h: Float, r: FloatArray, zoom: Float): Float {
        val e = Math.toRadians(deg.toDouble()).toFloat(); val dist = 8.4f
        eye[0] = BOX_W / 2 - fx * cos(e) * dist; eye[1] = 0.2f + sin(e) * dist; eye[2] = BOX_D / 2 - fz * cos(e) * dist
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], BOX_W / 2, 0.2f, BOX_D / 2, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, 36f, w / h, 1.5f, 30f)
        Matrix.multiplyMM(a, 0, proj, 0, view, 0)
        var x0 = 9f; var x1 = -9f; var y0 = 9f; var y1 = -9f
        for (k in 0 until 8) {
            p[0] = if (k and 1 == 0) -0.07f else BOX_W + 0.07f; p[1] = if (k and 2 == 0) -0.07f else BOX_H; p[2] = if (k and 4 == 0) -0.07f else BOX_D + 0.07f; p[3] = 1f
            Matrix.multiplyMV(q, 0, a, 0, p, 0)
            val x = q[0] / q[3]; val y = q[1] / q[3]; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
        }
        val rw = (r[2] - r[0]) / w * 2f; val rh = (r[3] - r[1]) / h * 2f
        val s = min(rw / (x1 - x0), rh / (y1 - y0)) * zoom
        val cx = (r[0] + r[2]) / w - 1f; val cy = 1f - (r[1] + r[3]) / h
        Matrix.setIdentityM(b, 0); b[0] = s; b[5] = s; b[12] = cx - s * (x0 + x1) / 2f; b[13] = cy - s * (y0 + y1) / 2f
        Matrix.multiplyMM(vp, 0, b, 0, a, 0)
        right[0] = view[0]; right[1] = view[4]; right[2] = view[8]; up[0] = view[1]; up[1] = view[5]; up[2] = view[9]
        return s * s * (x1 - x0) * (y1 - y0)
    }

    /** Le point du bac sous (x, y) en -1..1 ; [height] donne la hauteur de la matière. Faux à côté de la boîte. */
    inline fun pick(x: Float, y: Float, out: FloatArray, height: (Float, Float) -> Float): Boolean {
        val n = unproject(x, y, -1f); val ox = n[0]; val oy = n[1]; val oz = n[2]
        val f = unproject(x, y, 1f); var dx = f[0] - ox; var dy = f[1] - oy; var dz = f[2] - oz
        if (dy >= 0f) return false
        val l = 1f / kotlin.math.sqrt(dx * dx + dy * dy + dz * dz); dx *= l; dy *= l; dz *= l
        var t = (BOX_H - oy) / dy
        var k = 0
        while (k++ < 160) {
            val px = ox + dx * t; val py = oy + dy * t; val pz = oz + dz * t
            val hit = if (px in 0f..BOX_W && pz in 0f..BOX_D) py <= height(px, pz) else py <= 0f
            if (hit) break
            t += 0.012f
        }
        out[0] = ox + dx * t; out[1] = oz + dz * t
        // un peu de tolérance : un doigt sur la vitre compte
        val ok = out[0] > -0.22f && out[0] < BOX_W + 0.22f && out[1] > -0.22f && out[1] < BOX_D + 0.22f
        out[0] = out[0].coerceIn(0.03f, BOX_W - 0.03f); out[1] = out[1].coerceIn(0.03f, BOX_D - 0.03f)
        return ok
    }
    fun unproject(x: Float, y: Float, z: Float): FloatArray {
        p[0] = x; p[1] = y; p[2] = z; p[3] = 1f
        Matrix.multiplyMV(q, 0, inv, 0, p, 0)
        q[0] /= q[3]; q[1] /= q[3]; q[2] /= q[3]
        return q
    }
}
