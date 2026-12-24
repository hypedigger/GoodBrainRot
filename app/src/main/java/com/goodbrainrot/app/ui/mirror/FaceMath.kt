package com.goodbrainrot.app.ui.mirror

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Le carré qui entoure un visage dans l'image redressée : centre, côté, inclinaison (radians, sens des aiguilles). */
internal class FaceBox { var cx = 0f; var cy = 0f; var size = 0f; var angle = 0f }

/**
 * Une image de la caméra, en mémoire seulement : les plans Y, U, V, et le quart de tour qui la redresse.
 * Toujours la même mémoire, réécrite à chaque image, effacée en partant ; rien d'autre ne la garde.
 */
internal class Frame {
    var w = 0; private set
    var h = 0; private set
    /** Degrés, dans le sens des aiguilles, à appliquer pour que la tête soit en haut. */
    var turn = 0
    var y = ByteArray(0); private set
    var u = ByteArray(0); private set
    var v = ByteArray(0); private set
    val upW get() = if (turn % 180 == 0) w else h
    val upH get() = if (turn % 180 == 0) h else w

    fun size(w: Int, h: Int) {
        if (w == this.w && h == this.h) return
        this.w = w; this.h = h; y = ByteArray(w * h); u = ByteArray((w / 2) * (h / 2)); v = ByteArray((w / 2) * (h / 2))
    }
    fun wipe() { y.fill(0); u.fill(0); v.fill(0) }

    /** Remplit [out] ([n] × [n] × rouge, vert, bleu) en suivant [m] (case du carré → image redressée) ; dehors : noir. */
    fun sample(m: FloatArray, n: Int, out: FloatArray, gain: Float, bias: Float) {
        // redressée → capteur : sx = a·x + b·y + c
        val a: Float; val b: Float; val c: Float; val d: Float; val e: Float; val f: Float
        when (((turn % 360) + 360) % 360) {
            90 -> { a = 0f; b = 1f; c = 0f; d = -1f; e = 0f; f = h - 1f }
            180 -> { a = -1f; b = 0f; c = w - 1f; d = 0f; e = -1f; f = h - 1f }
            270 -> { a = 0f; b = -1f; c = w - 1f; d = 1f; e = 0f; f = 0f }
            else -> { a = 1f; b = 0f; c = 0f; d = 0f; e = 1f; f = 0f }
        }
        val sxi = a * m[0] + b * m[3]; val sxj = a * m[1] + b * m[4]; val sx0 = a * m[2] + b * m[5] + c
        val syi = d * m[0] + e * m[3]; val syj = d * m[1] + e * m[4]; val sy0 = d * m[2] + e * m[5] + f
        val cw = w / 2; var o = 0
        for (j in 0 until n) for (i in 0 until n) {
            val x = sx0 + sxi * i + sxj * j; val yy = sy0 + syi * i + syj * j
            if (x < 0f || yy < 0f || x >= w - 1f || yy >= h - 1f) { out[o++] = bias; out[o++] = bias; out[o++] = bias; continue }
            val ix = x.toInt(); val iy = yy.toInt(); val fx = x - ix; val fy = yy - iy; val at = iy * w + ix
            val top = (y[at].toInt() and 255) * (1f - fx) + (y[at + 1].toInt() and 255) * fx
            val low = (y[at + w].toInt() and 255) * (1f - fx) + (y[at + w + 1].toInt() and 255) * fx
            val l = top * (1f - fy) + low * fy
            val k = min(iy / 2, h / 2 - 1) * cw + min(ix / 2, cw - 1); val cb = (u[k].toInt() and 255) - 128f; val cr = (v[k].toInt() and 255) - 128f
            out[o++] = (l + 1.402f * cr).coerceIn(0f, 255f) * gain + bias
            out[o++] = (l - 0.344f * cb - 0.714f * cr).coerceIn(0f, 255f) * gain + bias
            out[o++] = (l + 1.772f * cb).coerceIn(0f, 255f) * gain + bias
        }
    }
}

/**
 * Le décodage des trois petits modèles (visage, 478 points, 52 expressions), écrit pour l'appli : ni MediaPipe Tasks ni ML Kit,
 * qui embarquent tous deux un envoi de statistiques. Kotlin pur, vérifié contre une référence indépendante.
 */
internal object FaceMath {
    const val BOXES = 896; const val POINTS = 478; const val FIND = 128; const val READ = 256
    /** Les points dont se sert le modèle des expressions, dans son ordre. */
    val SUBSET = intArrayOf(0, 1, 4, 5, 6, 7, 8, 10, 13, 14, 17, 21, 33, 37, 39, 40, 46, 52, 53, 54, 55, 58, 61, 63, 65, 66, 67, 70, 78, 80, 81, 82, 84, 87, 88, 91, 93, 95, 103, 105, 107, 109,
        127, 132, 133, 136, 144, 145, 146, 148, 149, 150, 152, 153, 154, 155, 157, 158, 159, 160, 161, 162, 163, 168, 172, 173, 176, 178, 181, 185, 191, 195, 197, 234, 246, 249, 251, 263, 267,
        269, 270, 276, 282, 283, 284, 285, 288, 291, 293, 295, 296, 297, 300, 308, 310, 311, 312, 314, 317, 318, 321, 323, 324, 332, 334, 336, 338, 356, 361, 362, 365, 373, 374, 375, 377, 378,
        379, 380, 381, 382, 384, 385, 386, 387, 388, 389, 390, 397, 398, 400, 402, 405, 409, 415, 454, 466, 468, 469, 470, 471, 472, 473, 474, 475, 476, 477)

    /** Centres des cases du détecteur : 16 × 16 cases doubles, puis 8 × 8 cases sextuples. */
    private val ANCHORS = FloatArray(BOXES * 2).also { a ->
        var o = 0
        for ((side, per) in arrayOf(16 to 2, 8 to 6)) for (y in 0 until side) for (x in 0 until side) repeat(per) { a[o++] = (x + 0.5f) / side; a[o++] = (y + 0.5f) / side }
    }

    /** Case du tenseur → image redressée, pour le carré [b] découpé en [n] × [n]. */
    fun crop(b: FaceBox, n: Int, m: FloatArray) {
        val c = cos(b.angle) * b.size / n; val s = sin(b.angle) * b.size / n
        m[0] = c; m[1] = -s; m[2] = b.cx - c * n / 2 + s * n / 2; m[3] = s; m[4] = c; m[5] = b.cy - s * n / 2 - c * n / 2
    }
    /** L'image entière dans un carré, pour chercher un visage. */
    fun whole(w: Int, h: Int, b: FaceBox) { b.cx = w / 2f; b.cy = h / 2f; b.size = max(w, h).toFloat(); b.angle = 0f }

    /** Le meilleur visage (sûr, et plutôt le plus proche) ; faux s'il n'y en a pas. */
    fun find(boxes: FloatArray, scores: FloatArray, w: Int, h: Int, out: FaceBox): Boolean {
        var best = -1; var top = 0f
        for (i in 0 until BOXES) {
            val s = scores[i]; if (s < 0f || s.isNaN()) continue                  // (moins d'une chance sur deux)
            val v = sigmoid(s) * sqrt(max(0f, boxes[i * 16 + 2]) / FIND)
            if (v > top) { top = v; best = i }
        }
        if (best < 0) return false
        val o = best * 16; val side = max(w, h).toFloat()
        fun px(k: Int) = (boxes[o + k] / FIND + ANCHORS[best * 2] - 0.5f) * side + w / 2f
        fun py(k: Int) = (boxes[o + k] / FIND + ANCHORS[best * 2 + 1] - 0.5f) * side + h / 2f
        out.cx = px(0); out.cy = py(1); out.size = max(boxes[o + 2], boxes[o + 3]) / FIND * side * 1.5f
        out.angle = atan2(py(7) - py(5), px(6) - px(4))
        return out.size > 8f
    }

    /** Les points, du carré découpé vers l'image redressée ([pts] : x, y). */
    fun project(raw: FloatArray, m: FloatArray, pts: FloatArray) {
        for (i in 0 until POINTS) { val x = raw[i * 3]; val y = raw[i * 3 + 1]; pts[i * 2] = m[0] * x + m[1] * y + m[2]; pts[i * 2 + 1] = m[3] * x + m[4] * y + m[5] }
    }

    /** Où regarder à l'image suivante : autour des points trouvés, sans repasser par le détecteur. */
    fun follow(pts: FloatArray, out: FaceBox) {
        val a = atan2(pts[263 * 2 + 1] - pts[33 * 2 + 1], pts[263 * 2] - pts[33 * 2]); val c = cos(a); val s = sin(a)
        var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        for (i in 0 until POINTS) { val x = pts[i * 2]; val y = pts[i * 2 + 1]; val u = c * x + s * y; val v = c * y - s * x; x0 = min(x0, u); x1 = max(x1, u); y0 = min(y0, v); y1 = max(y1, v) }
        val u = (x0 + x1) / 2f; val v = (y0 + y1) / 2f
        out.cx = c * u - s * v; out.cy = s * u + c * v; out.size = max(x1 - x0, y1 - y0) * 1.5f; out.angle = a
    }

    fun sigmoid(x: Float) = 1f / (1f + exp(-x.coerceIn(-80f, 80f)))
}

/**
 * Ce que fait le visage, prêt à être copié DANS UN MIROIR : la gauche de l'enfant est à gauche de l'écran.
 * Chaque enfant a sa propre expression de repos : elle s'apprend toute seule, en quelques secondes.
 */
internal class FaceMood {
    val now = FloatArray(COUNT)
    private val rest = FloatArray(COUNT) { REST[it] }
    fun reset() { for (i in rest.indices) rest[i] = REST[i]; now.fill(0f) }

    /** [raw] : les points dans le carré ; [e] : les 52 expressions ; [tongue] : la langue ; [box], [w], [h] : la place dans l'image. */
    fun read(raw: FloatArray, e: FloatArray, tongue: Float, box: FaceBox, w: Int, h: Int, dt: Float) {
        fun d(a: Int, b: Int): Float { val x = raw[a * 3] - raw[b * 3]; val y = raw[a * 3 + 1] - raw[b * 3 + 1]; return sqrt(x * x + y * y) }
        now[ROLL] = box.angle
        now[YAW] = -atan2(raw[454 * 3 + 2] - raw[234 * 3 + 2], raw[454 * 3] - raw[234 * 3])
        now[PITCH] = tuned(PITCH, atan2(raw[152 * 3 + 2] - raw[10 * 3 + 2], raw[152 * 3 + 1] - raw[10 * 3 + 1]), dt, 0.25f)
        now[X] = -(box.cx / w - 0.5f) * 2f; now[Y] = (0.5f - box.cy / h) * 2f; now[SIZE] = box.size / h
        val tall = max(1f, d(10, 152))
        now[OPEN] = ramp(max(d(13, 14) / tall - 0.012f, 0f), 0.02f, 0.24f)
        now[BLINK_L] = ramp(tuned(BLINK_L, e[9], dt, 1f), 0.22f, 0.48f); now[BLINK_R] = ramp(tuned(BLINK_R, e[10], dt, 1f), 0.22f, 0.48f)
        // (les deux yeux vont souvent ensemble : un petit écart n'est pas un clin d'œil)
        if (abs(now[BLINK_L] - now[BLINK_R]) < 0.30f) { val m = (now[BLINK_L] + now[BLINK_R]) / 2f; now[BLINK_L] = m; now[BLINK_R] = m }
        now[SMILE] = ramp((e[44] + e[45]) / 2f, 0.15f, 0.80f) - 0.8f * ramp((e[30] + e[31]) / 2f, 0.2f, 0.7f)
        now[KISS] = ramp(max(e[38], e[32]), 0.35f, 0.90f) * (1f - max(0f, now[SMILE]))
        now[BROW_UP] = ramp(tuned(BROW_UP, (e[3] * 2f + e[4] + e[5]) / 4f, dt, 1f), 0.12f, 0.55f)
        now[BROW_DOWN] = ramp(tuned(BROW_DOWN, (e[1] + e[2]) / 2f, dt, 1f), 0.15f, 0.60f)
        now[TONGUE] = ramp(tongue, 0.45f, 0.85f)
        now[LOOK_X] = ((e[13] + e[16] - e[15] - e[14]) / 2f).coerceIn(-1f, 1f); now[LOOK_Y] = ((e[17] + e[18] - e[11] - e[12]) / 2f).coerceIn(-1f, 1f)
    }

    /** L'écart au repos ; le repos suit vite vers le bas ([down] < 1 : dans les deux sens), très lentement vers le haut. */
    private fun tuned(k: Int, v: Float, dt: Float, down: Float): Float {
        val speed = if (v < rest[k]) 0.8f * down else if (down < 1f) 0.8f * down else 0.025f
        rest[k] += (v - rest[k]) * (1f - exp(-dt * speed)); return v - rest[k]
    }
    private fun ramp(v: Float, a: Float, b: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    companion object {
        const val YAW = 0; const val PITCH = 1; const val ROLL = 2; const val X = 3; const val Y = 4; const val SIZE = 5
        const val OPEN = 6; const val SMILE = 7; const val KISS = 8; const val BLINK_L = 9; const val BLINK_R = 10
        const val BROW_UP = 11; const val BROW_DOWN = 12; const val TONGUE = 13; const val LOOK_X = 14; const val LOOK_Y = 15; const val COUNT = 16
        private val REST = FloatArray(COUNT).also { it[PITCH] = 0.10f; it[BLINK_L] = 0.10f; it[BLINK_R] = 0.10f; it[BROW_UP] = 0.05f; it[BROW_DOWN] = 0.05f }
    }
}
