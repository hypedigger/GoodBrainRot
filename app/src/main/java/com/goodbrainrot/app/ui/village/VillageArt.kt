package com.goodbrainrot.app.ui.village

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.DrawableRes
import com.goodbrainrot.app.R
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Le village aux cerbères — le dessin. Chaque pièce est une image détourée, posée sur un terrain vu en perspective, avec son ombre
// couchée sur le sol. Rien n'est figé : les feuillages se balancent, les bêtes respirent, chaque tête de cerbère vit sa vie.
// ===========================================================================

/** Le terrain à l'écran : un trapèze, [side] cases de côté. */
internal class Ground(val side: Int, private val cx: Float, private val top: Float, private val topW: Float, private val bottomW: Float, private val height: Float) {
    private val to = Matrix(); private val back = Matrix(); private val p = FloatArray(2)
    init {
        val n = side.toFloat(); val b = top + height
        to.setPolyToPoly(floatArrayOf(0f, 0f, n, 0f, n, n, 0f, n), 0, floatArrayOf(cx - topW / 2f, top, cx + topW / 2f, top, cx + bottomW / 2f, b, cx - bottomW / 2f, b), 0, 4); to.invert(back)
    }
    val left get() = cx - bottomW / 2f; val bottom get() = top + height; val y0 get() = top; val width get() = bottomW
    fun x(col: Float, row: Float): Float { p[0] = col + 0.5f; p[1] = row + 0.5f; to.mapPoints(p); return p[0] }
    fun y(col: Float, row: Float): Float { p[0] = col + 0.5f; p[1] = row + 0.5f; to.mapPoints(p); return p[1] }
    /** Largeur d'une case à cette rangée. */
    fun cell(row: Float) = x(0.5f, row) - x(-0.5f, row)
    /** La case sous le doigt, −1 en dehors ; un doigt un peu à côté du bord compte encore. */
    fun hit(px: Float, py: Float): Int { p[0] = px; p[1] = py; back.mapPoints(p); if (p[0] < -0.35f || p[1] < -0.35f || p[0] > side + 0.35f || p[1] > side + 0.35f) return -1; return p[1].toInt().coerceIn(0, side - 1) * side + p[0].toInt().coerceIn(0, side - 1) }
    /** Le contour d'une case, en huit nombres. */
    fun corners(cell: Int, inset: Float): FloatArray { val c = (cell % side).toFloat(); val r = (cell / side).toFloat(); val a = inset; return floatArrayOf(c + a, r + a, c + 1 - a, r + a, c + 1 - a, r + 1 - a, c + a, r + 1 - a).also { to.mapPoints(it) } }

    /** Les parcelles : un joint creux, une arête claire du côté du soleil, un damier à peine visible. À poser sur la photo du sol. */
    fun plots(): Bitmap {
        val w = bottomW.toInt().coerceAtLeast(1); val h = height.toInt().coerceAtLeast(1); val px = IntArray(w * h); val line = FloatArray(w * 2)
        for (j in 0 until h) {
            for (i in 0 until w) { line[2 * i] = left + i + 0.5f; line[2 * i + 1] = top + j + 0.5f }
            back.mapPoints(line)
            for (i in 0 until w) {
                val wob = 0.012f * sin(i * 0.043f + j * 0.021f) + 0.010f * sin(j * 0.057f - i * 0.017f); val u = line[2 * i] + wob; val v = line[2 * i + 1] + wob * 0.8f; if (u < 0f || v < 0f || u > side || v > side) continue
                val fu = u - floor(u); val fv = v - floor(v); val qx = max(abs(fu - 0.5f) - 0.325f, 0f); val qy = max(abs(fv - 0.5f) - 0.325f, 0f); val d = hypot(qx, qy) - 0.13f
                val inside = (-d / 0.020f).coerceIn(0f, 1f); val e = (d + 0.022f) / 0.024f; val edge = exp(-e * e) * (if (fu + fv < 1f) 1f else -1f)
                var lum = 0.07f + 0.13f * edge - (if ((floor(u).toInt() + floor(v).toInt()) % 2 == 0) 0f else 0.075f); lum = lum * inside - 0.46f * (1f - inside)
                val a = (min(1f, abs(lum)) * 255f).toInt(); px[j * w + i] = (a shl 24) or (if (lum > 0f) 0xFFF3D0 else 0x1E160C)
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** Une image détourée : [wide] sa largeur en cases, [foot] de combien son bas descend sous le centre de la case (en hauteurs de case), [sway] ce que le vent en fait, [sit] où est posé son milieu (en largeurs, au-dessus du bas). */
internal class Sprite(val image: Bitmap, val shadow: Bitmap, val wide: Float, val foot: Float, val sway: Float, val sit: Float)

/** Les mines d'une tête de cerbère. Sur l'image de base, les trois boudent. */
internal enum class Face { POUT, YAWN, GRIN, SLEEP }

/** Ce que fait chaque tête de chaque cerbère, à chaque instant : rien n'est tiré au sort en route, tout vient du temps. */
internal object DogMind {
    private fun dice(id: Int, head: Int, k: Int): Int { var h = id * 73856093 xor head * 19349663 xor k * 83492791; h = h xor (h ushr 13); h *= 0x5bd1e995; return (h xor (h ushr 15)) and 0x7fffffff }
    private fun beat(id: Int, head: Int) = 2.3f + 0.35f * (dice(id, head, 7) % 5)
    private fun mood(id: Int, head: Int, k: Int): Face { val d = dice(id, head, k) % 100; return if (d < 52) Face.POUT else if (d < 68) Face.YAWN else Face.GRIN }
    /** Combien la mine [f] recouvre la moue de base, de 0 à 1. */
    fun show(id: Int, head: Int, f: Face, t: Float): Float {
        val b = beat(id, head); val q = t / b + head * 0.37f; val k = floor(q).toInt(); val into = (q - k) * b; val now = mood(id, head, k); val was = mood(id, head, k - 1); val mix = (into / 0.14f).coerceIn(0f, 1f)
        if (f == Face.SLEEP) { val c = (t + 1.3f * head + 0.7f * (id % 5)) % (3.4f + 0.4f * head); return if (now == Face.YAWN) 0f else if (c < 0.12f) 1f else 0f }   // un clin d'œil
        return if (now == f) (if (was == f) 1f else mix) else if (was == f) 1f - mix else 0f
    }
    /** Angle de la tête, en radians : elle dodeline, se penche quand elle ricane, se rejette en arrière quand elle bâille. */
    fun tilt(id: Int, head: Int, t: Float): Float { val p = dice(id, head, 3) % 628 / 100f; return 0.045f * sin(t * (0.9f + 0.17f * head) + p) + 0.022f * sin(t * 2.3f + p * 2f) + (head - 1) * -0.07f * show(id, head, Face.GRIN, t) + (head - 1) * 0.05f * show(id, head, Face.YAWN, t) }
    fun rise(id: Int, head: Int, t: Float): Float { val p = dice(id, head, 4) % 628 / 100f; return 0.010f * sin(t * 1.7f + p) - 0.020f * show(id, head, Face.YAWN, t) }
}

internal class VillageArt(res: Resources) {
    private class Shape(@DrawableRes val res: Int, val wide: Float, val foot: Float, val sway: Float = 0f, val sit: Float = 0.11f)
    private val sprites = HashMap<Piece, Sprite>(); private val faces: Array<Array<Bitmap?>>
    private fun image(res: Resources, id: Int, small: Int = 1): Bitmap = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false; inSampleSize = small })
    init {
        for ((p, s) in SHAPES) { val b = image(res, s.res); sprites[p] = Sprite(b, shadowOf(b), s.wide, s.foot, s.sway, s.sit) }
        faces = Array(3) { h -> Array(Face.entries.size) { f -> if (f == 0) null else image(res, FACES[h][f - 1]) } }
    }
    operator fun get(p: Piece): Sprite = sprites.getValue(p)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val dark = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0xFF140E06.toInt() }
    private val dust = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(0xFFEDE2C4.toInt(), 0x99E6D9B6.toInt(), 0x00E6D9B6), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP) }
    private val m = Matrix(); private val values = FloatArray(9); private val rect = RectF(); private val mesh = FloatArray((MW + 1) * (MH + 1) * 2)
    private val spot = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(0xFF140E06.toInt(), 0xA0140E06.toInt(), 0x00140E06), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP) }

    /** L'ombre d'une chose, couchée vers la droite, et l'ombre de contact dessous. À dessiner avant toutes les images. */
    fun shadow(c: Canvas, p: Piece, x: Float, y: Float, cell: Float, wide: Float, tall: Float, lift: Float, alpha: Float) {
        val s = this[p]; val w = s.wide * cell * wide; val h = s.wide * cell * tall * s.image.height / s.image.width; val base = y - s.sit * w; val k = w / s.image.width * SMALL; val kh = h / s.image.height * SMALL; val far = lift * cell * 0.5f
        c.save(); values[0] = 1f; values[1] = -SUN_X; values[2] = SUN_X * base + far; values[3] = 0f; values[4] = -SUN_Y; values[5] = base * (1f + SUN_Y) + far * 0.5f; values[6] = 0f; values[7] = 0f; values[8] = 1f; m.setValues(values); c.concat(m)
        dark.alpha = (125 * alpha * (1f - 0.4f * lift.coerceIn(0f, 1f))).toInt(); rect.set(x - w / 2f - PAD * k, y - h - PAD * kh, x + w / 2f + PAD * k, y + PAD * kh); c.drawBitmap(s.shadow, null, rect, dark); c.restore()
        c.save(); c.translate(x + 0.03f * w, y - s.sit * w); c.scale(w * 0.60f, w * 0.25f); spot.alpha = (150 * alpha * (1f - 0.7f * lift.coerceIn(0f, 1f))).toInt(); c.drawCircle(0f, 0f, 1f, spot); c.restore()
    }

    /** Un flocon de poussière, au contour fondu. */
    fun puff(c: Canvas, x: Float, y: Float, r: Float, alpha: Float) { c.save(); c.translate(x, y); c.scale(r, r * 0.8f); dust.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt(); c.drawCircle(0f, 0f, 1f, dust); c.restore() }

    /** L'image, son bas en ([x], [y]). [id] : quel cerbère ; [doze] : combien chaque tête dort ; [lean] : de combien elle se penche (en largeurs). */
    fun draw(c: Canvas, p: Piece, x: Float, y: Float, cell: Float, t: Float, wide: Float = 1f, tall: Float = 1f, alpha: Float = 1f, id: Int = 0, doze: FloatArray? = null, lean: Float = 0f, dir: Int = 0) {
        val s = this[p]; val w = s.wide * cell * wide; val breath = if (p == Piece.SLEEPER) 0.022f * sin(t * 1.9f + id) else if (p == Piece.DOG) 0.012f * sin(t * 3.1f + id) else 0f; val h = s.wide * cell * tall * s.image.height / s.image.width * (1f + breath); paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        if (p != Piece.DOG && s.sway == 0f && lean == 0f) { rect.set(x - w / 2f, y - h, x + w / 2f, y); c.drawBitmap(s.image, null, rect, paint); return }
        val wind = s.sway * (sin(t * 1.25f + x * 0.013f) + 0.45f * sin(t * 2.9f + y * 0.02f)); var i = 0
        for (j in 0..MH) for (k in 0..MW) { var u = k / MW.toFloat(); var v = j / MH.toFloat(); val up = 1f - v
            if (p == Piece.DOG) { val u0 = u; val v0 = v; for (g in 0..2) { val a = u0 - HU[g]; val b = (v0 - HV[g]) * 0.72f; val f = 1f - (hypot(a, b) / 0.235f).coerceIn(0f, 1f); if (f <= 0f) continue
                val awake = 1f - (doze?.get(g) ?: 0f); val r = f * f * (3f - 2f * f); val ang = r * (DogMind.tilt(id, g, t) * awake + (g - 1) * 0.09f * (1f - awake)); val py = v0 - (HV[g] + 0.26f); u -= sin(ang) * py * 0.72f; v += r * (DogMind.rise(id, g, t) * awake + 0.030f * (1f - awake)) + sin(ang) * a * 1.3f } }
            u += (wind + lean) * up * up + dir * 0.03f * up; mesh[i++] = x - w / 2f + u * w; mesh[i++] = y - h + v * h }
        c.drawBitmapMesh(s.image, MW, MH, mesh, 0, null, 0, paint)
        if (p == Piece.DOG) for (g in 0..2) { val d = doze?.get(g) ?: 0f
            for (f in Face.entries) { val b = faces[g][f.ordinal] ?: continue; val a = if (f == Face.SLEEP) max(d, DogMind.show(id, g, f, t)) else DogMind.show(id, g, f, t) * (1f - d); if (a <= 0.01f) continue; paint.alpha = (255 * alpha * a).toInt(); c.drawBitmapMesh(b, MW, MH, mesh, 0, null, 0, paint) } }
    }

    companion object {
        /** Le soleil du décor vient du fond, à gauche : toutes les ombres vont vers la droite et un peu vers nous. */
        private const val SUN_X = 0.62f; private const val SUN_Y = 0.24f
        private const val SMALL = 4; private const val PAD = 10; private const val MW = 14; private const val MH = 10
        /** Le centre des trois têtes dans l'image du cerbère. */
        private val HU = floatArrayOf(0.229f, 0.510f, 0.791f); private val HV = floatArrayOf(0.337f, 0.234f, 0.337f)
        /** La silhouette, floue et réduite. */
        private fun shadowOf(b: Bitmap): Bitmap {
            val w = b.width / SMALL; val h = b.height / SMALL; val small = Bitmap.createScaledBitmap(b, w, h, true); val off = IntArray(2)
            val soft = small.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(3.5f, BlurMaskFilter.Blur.NORMAL) }, off); val out = Bitmap.createBitmap(w + 2 * PAD, h + 2 * PAD, Bitmap.Config.ALPHA_8); Canvas(out).drawBitmap(soft, (PAD + off[0]).toFloat(), (PAD + off[1]).toFloat(), Paint()); return out
        }
        private val SHAPES = mapOf(
            Piece.GRASS to Shape(R.drawable.vl_grass, 0.78f, 0.34f, 0.010f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_bush, 0.82f, 0.36f, 0.006f, 0.17f), Piece.TREE to Shape(R.drawable.vl_tree, 1.12f, 0.30f, 0.010f),
            Piece.HOUSE to Shape(R.drawable.vl_house, 1.0f, 0.42f), Piece.MANOR to Shape(R.drawable.vl_manor, 1.04f, 0.44f), Piece.CASTLE to Shape(R.drawable.vl_castle, 0.94f, 0.46f), Piece.PALACE to Shape(R.drawable.vl_palace, 1.06f, 0.46f),
            Piece.DOG to Shape(R.drawable.vl_dog, 1.02f, 0.36f), Piece.SLEEPER to Shape(R.drawable.vl_sleeper, 0.88f, 0.31f), Piece.KENNEL to Shape(R.drawable.vl_kennel, 0.94f, 0.38f), Piece.GUARDIAN to Shape(R.drawable.vl_guardian, 0.98f, 0.44f),
            Piece.SEED to Shape(R.drawable.vl_seed, 0.52f, 0.32f, 0.004f), Piece.BONE to Shape(R.drawable.vl_bone, 0.70f, 0.34f)
        )
        private val FACES = arrayOf(intArrayOf(R.drawable.vl_dog_0_yawn, R.drawable.vl_dog_0_grin, R.drawable.vl_dog_0_sleep), intArrayOf(R.drawable.vl_dog_1_yawn, R.drawable.vl_dog_1_grin, R.drawable.vl_dog_1_sleep), intArrayOf(R.drawable.vl_dog_2_yawn, R.drawable.vl_dog_2_grin, R.drawable.vl_dog_2_sleep))
        /** Le décor, réduit à ce que l'écran sait montrer. */
        fun ground(res: Resources, wide: Boolean, px: Int): Bitmap = BitmapFactory.decodeResource(res, if (wide) R.drawable.vl_ground_wide else R.drawable.vl_ground_tall, BitmapFactory.Options().apply { inScaled = false; inSampleSize = if (px < 700) 2 else 1 })
    }
}
