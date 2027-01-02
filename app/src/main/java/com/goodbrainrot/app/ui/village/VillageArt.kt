package com.goodbrainrot.app.ui.village

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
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

    /** De combien l'image des dalles déborde du terrain, pour leur ombre. */
    val pad = (bottomW / side * 0.14f).toInt() + 2

    /** Les dalles : une pierre claire et mate par case, un ton sur deux, avec son épaisseur et son ombre sur le sol. À poser [pad] pixels en haut et à gauche du terrain. */
    fun plots(o: Lots): Bitmap {
        val w = bottomW.toInt().coerceAtLeast(1) + 2 * pad; val h = height.toInt().coerceAtLeast(1) + 2 * pad; val px = IntArray(w * h); val line = FloatArray(w * 2); val soft = 1.1f * side / bottomW
        fun red(c: Int) = (c shr 16 and 255).toFloat()
        fun green(c: Int) = (c shr 8 and 255).toFloat()
        fun blue(c: Int) = (c and 255).toFloat()
        for (j in 0 until h) {
            for (i in 0 until w) { line[2 * i] = left - pad + i + 0.5f; line[2 * i + 1] = top - pad + j + 0.5f }
            back.mapPoints(line)
            for (i in 0 until w) {
                val cu = floor(line[2 * i]).coerceIn(0f, side - 1f); val cv = floor(line[2 * i + 1]).coerceIn(0f, side - 1f); val a = line[2 * i] - cu - 0.5f; val b = line[2 * i + 1] - cv - MID; if (abs(a) > 0.7f || abs(b) > 0.75f) continue
                val body = slab(a, b - THICK / 2f, THICK / 2f); val shade = o.shade * smooth((0.075f - slab(a - 0.018f, b - THICK / 2f - 0.030f, THICK / 2f)) / 0.12f); val solid = (0.5f - body / soft).coerceIn(0f, 1f)
                val alpha = solid + (1f - solid) * shade; if (alpha < 0.004f) continue
                val d = slab(a, b, 0f); val face = (0.5f - d / soft).coerceIn(0f, 1f); val tone = if ((cu + cv).toInt() % 2 == 0) o.light else o.check
                // l'arête attrape le jour en haut à gauche ; un grain de calcaire, à peine visible
                val rim = smooth((d + 0.040f) / 0.040f) * (if (a + b < 0f) 0.45f else -0.07f); var n = i * 374761393 + j * 668265263; n = (n xor (n ushr 13)) * 1274126177; val grain = 1f + 0.020f * (((n ushr 16) and 255) / 255f - 0.5f) + 0.012f * sin(i * 0.031f + 1.7f * sin(j * 0.023f)) * sin(j * 0.037f + cu * 2f + cv)
                val deep = 1f - 0.22f * ((b - 0.36f) / 0.14f).coerceIn(0f, 1f)
                fun mix(t: Float, s: Float, g: Float): Int { val up = (if (rim > 0f) t + (255f - t) * rim else t * (1f + rim)) * grain; val c = s * deep + (up - s * deep) * face; return ((c * solid + g * (1f - solid) * shade) / alpha).toInt().coerceIn(0, 255) }
                px[j * w + i] = ((alpha * 255f).toInt() shl 24) or (mix(red(tone), red(o.side), red(o.dark)) shl 16) or (mix(green(tone), green(o.side), green(o.dark)) shl 8) or mix(blue(tone), blue(o.side), blue(o.dark))
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
    private companion object {
        /** Milieu du dessus d'une dalle dans sa case, et son épaisseur, en cases. */
        const val MID = 0.465f; const val THICK = 0.055f
        fun smooth(x: Float): Float { val q = x.coerceIn(0f, 1f); return q * q * (3f - 2f * q) }
        /** Distance au bord d'une dalle aux coins ronds, négative dedans ; [more] : de combien elle s'allonge vers le bas et vers le haut. */
        fun slab(a: Float, b: Float, more: Float): Float { val qx = abs(a) - 0.455f + 0.13f; val qy = abs(b) - 0.435f - more + 0.13f; return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - 0.13f }
    }
}

/** Une image détourée : [wide] sa largeur en cases, [foot] de combien son bas descend sous le centre de la case (en hauteurs de case), [sway] ce que le vent en fait, [sit] où est posé son milieu (en largeurs, au-dessus du bas), [glow] ce qui y brûle et coule. */
internal class Sprite(val image: Bitmap, val shadow: Bitmap, val wide: Float, val foot: Float, val sway: Float, val sit: Float, val glow: Bitmap?)

/** Les mines d'une tête de cerbère : gueule fermée sur l'image de base, grande ouverte, tous crocs dehors, yeux fermés. */
internal enum class Face { SHUT, YAWN, SNARL, BLINK }

/** Ce que fait chaque tête de chaque cerbère, à chaque instant : rien n'est tiré au sort en route, tout vient du temps. */
internal object DogMind {
    private fun dice(id: Int, head: Int, k: Int): Int { var h = id * 73856093 xor head * 19349663 xor k * 83492791; h = h xor (h ushr 13); h *= 0x5bd1e995; return (h xor (h ushr 15)) and 0x7fffffff }
    private fun beat(id: Int, head: Int) = 2.3f + 0.35f * (dice(id, head, 7) % 5)
    private fun mood(id: Int, head: Int, k: Int): Face { val d = dice(id, head, k) % 100; return if (d < 52) Face.SHUT else if (d < 68) Face.YAWN else Face.SNARL }
    /** Combien la mine [f] recouvre l'image de base, de 0 à 1. */
    fun show(id: Int, head: Int, f: Face, t: Float): Float {
        val b = beat(id, head); val q = t / b + head * 0.37f; val k = floor(q).toInt(); val into = (q - k) * b; val now = mood(id, head, k); val was = mood(id, head, k - 1); val mix = (into / 0.14f).coerceIn(0f, 1f)
        if (f == Face.BLINK) { val c = (t + 1.3f * head + 0.7f * (id % 5)) % (3.4f + 0.4f * head); return if (now == Face.YAWN) 0f else if (c < 0.12f) 1f else 0f }   // un clin d'œil
        return if (now == f) (if (was == f) 1f else mix) else if (was == f) 1f - mix else 0f
    }
    /** Angle de la tête, en radians : elle dodeline, se penche quand elle montre les crocs, se rejette en arrière quand elle ouvre la gueule. */
    fun tilt(id: Int, head: Int, t: Float): Float { val p = dice(id, head, 3) % 628 / 100f; return 0.045f * sin(t * (0.9f + 0.17f * head) + p) + 0.022f * sin(t * 2.3f + p * 2f) + (head - 1) * -0.07f * show(id, head, Face.SNARL, t) + (head - 1) * 0.05f * show(id, head, Face.YAWN, t) }
    fun rise(id: Int, head: Int, t: Float): Float { val p = dice(id, head, 4) % 628 / 100f; return 0.010f * sin(t * 1.7f + p) - 0.020f * show(id, head, Face.YAWN, t) }
}

/** Les images d'un décor, et de quoi les poser au sol sous sa lumière. */
internal class VillageArt(res: Resources, val place: Place) {
    private val sprites = HashMap<Piece, Sprite>(); private val faces: Array<Array<Bitmap?>>
    private fun image(res: Resources, id: Int, small: Int = 1): Bitmap = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false; inSampleSize = small })
    init {
        for ((p, s) in place.shapes) { val b = image(res, s.res); sprites[p] = Sprite(b, shadowOf(b), s.wide, s.foot, s.sway, s.sit, GLOW[p]?.let { glowOf(b, it) }) }
        faces = Array(3) { h -> Array(Face.entries.size) { f -> if (f == 0) null else image(res, FACES[h][f - 1]) } }
    }
    /** Le cerbère en feu, filmé : quatre secondes qui se referment sur elles-mêmes, en [FILM] images rangées sur une seule planche. */
    private val film = image(res, R.drawable.vl_fire_film); private val cut = android.graphics.Rect()
    operator fun get(p: Piece): Sprite = sprites.getValue(p)

    private val sun = place.light; private val tint = if (sun.tint == 0xFFFFFF) null else LightingColorFilter(sun.tint, 0)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val dark = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0xFF140E06.toInt() }
    private val dust = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(0xFF000000.toInt() or place.dust, 0x99000000.toInt() or place.dust, place.dust), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP) }
    private val m = Matrix(); private val values = FloatArray(9); private val rect = RectF(); private val mesh = FloatArray((MW + 1) * (MH + 1) * 2)
    /** La lave et le feu : une bande claire qui passe sur ce qui brûle. En hauteurs d'image. */
    private val stream = android.graphics.LinearGradient(0f, 0f, 0.035f, 0.17f, intArrayOf(0x00FFF0A8, 0x00FFF0A8, 0xFFFFF0A8.toInt(), 0x00FFF0A8), floatArrayOf(0f, 0.25f, 0.62f, 1f), android.graphics.Shader.TileMode.REPEAT); private val hot = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = stream }
    private val ember = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(0xE0FF9A2E.toInt(), 0x70FF7A1E, 0x00FF6A10), floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP) }
    private val spot = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(0xFF140E06.toInt(), 0xA0140E06.toInt(), 0x00140E06), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP) }

    /** L'ombre d'une chose, couchée du côté où la lumière du décor l'envoie, et l'ombre de contact dessous. À dessiner avant toutes les images. */
    fun shadow(c: Canvas, p: Piece, x: Float, y: Float, cell: Float, wide: Float, tall: Float, lift: Float, alpha: Float) {
        val s = this[p]; val w = s.wide * cell * wide; val h = s.wide * cell * tall * s.image.height / s.image.width; val base = y - s.sit * w; val k = w / s.image.width * SMALL; val kh = h / s.image.height * SMALL; val far = lift * cell * 0.5f
        c.save(); values[0] = 1f; values[1] = -sun.sunX; values[2] = sun.sunX * base + far; values[3] = 0f; values[4] = -sun.sunY; values[5] = base * (1f + sun.sunY) + far * 0.5f; values[6] = 0f; values[7] = 0f; values[8] = 1f; m.setValues(values); c.concat(m)
        dark.alpha = (sun.cast * alpha * (1f - 0.4f * lift.coerceIn(0f, 1f))).toInt(); rect.set(x - w / 2f - PAD * k, y - h - PAD * kh, x + w / 2f + PAD * k, y + PAD * kh); c.drawBitmap(s.shadow, null, rect, dark); c.restore()
        if (p == Piece.SLEEPER || p == Piece.GUARDIAN) { c.save(); c.translate(x, y - s.sit * w); c.scale(w * 0.66f, w * 0.30f); ember.alpha = (130 * alpha * (1f - lift.coerceIn(0f, 1f))).toInt(); c.drawCircle(0f, 0f, 1f, ember); c.restore() }   // le feu rougeoie sur la pierre
        c.save(); c.translate(x + 0.03f * w, y - s.sit * w); c.scale(w * 0.60f, w * 0.25f); spot.alpha = (sun.contact * alpha * (1f - 0.7f * lift.coerceIn(0f, 1f))).toInt(); c.drawCircle(0f, 0f, 1f, spot); c.restore()
    }

    /** Un flocon de poussière, au contour fondu. */
    fun puff(c: Canvas, x: Float, y: Float, r: Float, alpha: Float) { c.save(); c.translate(x, y); c.scale(r, r * 0.8f); dust.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt(); c.drawCircle(0f, 0f, 1f, dust); c.restore() }

    /** L'image, son bas en ([x], [y]). [id] : quel cerbère ; [rage] : combien chaque tête a la gueule ouverte, prête à prendre feu ; [lean] : de combien elle se penche (en largeurs). */
    fun draw(c: Canvas, p: Piece, x: Float, y: Float, cell: Float, t: Float, wide: Float = 1f, tall: Float = 1f, alpha: Float = 1f, id: Int = 0, rage: FloatArray? = null, lean: Float = 0f, dir: Int = 0) {
        val s = this[p]; val w = s.wide * cell * wide; val breath = if (p == Piece.DOG) 0.012f * sin(t * 3.1f + id) else 0f; val flame = if (p == Piece.GUARDIAN) CROWN else 0f; val h = s.wide * cell * tall * s.image.height / s.image.width * (1f + breath); paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt(); paint.colorFilter = if (p in Place.SHARED) tint else null
        if (p == Piece.SLEEPER) {   // chacun à son moment du film : deux voisins ne bougent jamais ensemble
            val n = Math.floorMod((t * FPS).toInt() + id * 29, FILM); val fw = film.width / COLS; val fh = film.height / (FILM / COLS); cut.set(n % COLS * fw, n / COLS * fh, n % COLS * fw + fw, n / COLS * fh + fh)
            val dw = w * ROOM; val dh = s.wide * cell * tall * ROOM * fh / fw; rect.set(x - dw / 2f, y - dh * (1f - UNDER), x + dw / 2f, y + dh * UNDER); c.drawBitmap(film, cut, rect, paint); return
        }
        rect.set(x - w / 2f, y - h, x + w / 2f, y)
        if (p != Piece.DOG && s.sway == 0f && lean == 0f && flame == 0f) { c.drawBitmap(s.image, null, rect, paint); if (s.glow != null) flow(c, s.glow, p, h, t, alpha); return }
        val wind = s.sway * (sin(t * 1.25f + x * 0.013f) + 0.45f * sin(t * 2.9f + y * 0.02f)); var i = 0
        for (j in 0..MH) for (k in 0..MW) { var u = k / MW.toFloat(); var v = j / MH.toFloat(); val up = 1f - v
            if (p == Piece.DOG) { val u0 = u; val v0 = v; for (g in 0..2) { val a = u0 - HU[g]; val b = (v0 - HV[g]) * TALL; val f = 1f - (hypot(a, b) / REACH).coerceIn(0f, 1f); if (f <= 0f) continue
                val calm = 1f - (rage?.get(g) ?: 0f); val r = f * f * (3f - 2f * f); val ang = r * (DogMind.tilt(id, g, t) * calm + (g - 1) * 0.08f * (1f - calm)); val py = v0 - (HV[g] + 0.17f); u -= sin(ang) * py * TALL; v += r * (DogMind.rise(id, g, t) * calm - 0.022f * (1f - calm)) + sin(ang) * a / TALL } }
            // les flammes ondulent et s'étirent, d'autant plus qu'elles sont hautes ; les têtes et les bûches ne bougent presque pas
            if (flame > 0f) { val k0 = ((up - 1f + flame) / flame).coerceIn(0f, 1f); val k2 = k0 * k0; u += k2 * (0.022f * sin(t * 5.3f + v * 8f + x * 0.01f) + 0.012f * sin(t * 8.9f - v * 13f + y * 0.01f)); v -= 0.035f * flame * k2 * sin(t * 6.7f + u * 7f + x * 0.02f) }
            u += (wind + lean) * up * up + dir * 0.03f * up; mesh[i++] = x - w / 2f + u * w; mesh[i++] = y - h + v * h }
        c.drawBitmapMesh(s.image, MW, MH, mesh, 0, null, 0, paint)
        if (s.glow != null && lean == 0f) flow(c, s.glow, p, h, t, alpha)
        if (p == Piece.DOG) for (g in 0..2) { val d = rage?.get(g) ?: 0f
            for (f in Face.entries) { val b = faces[g][f.ordinal] ?: continue; val a = if (f == Face.YAWN) max(d, DogMind.show(id, g, f, t)) else DogMind.show(id, g, f, t) * (1f - d); if (a <= 0.01f) continue; paint.alpha = (255 * alpha * a).toInt(); c.drawBitmapMesh(b, MW, MH, mesh, 0, null, 0, paint) } }
    }

    /** La lave descend, le feu monte : le même éclat glisse sur ce qui brûle, sans jamais s'arrêter. */
    private fun flow(c: Canvas, glow: Bitmap, p: Piece, h: Float, t: Float, alpha: Float) {
        val way = if (p == Piece.GUARDIAN) 0.34f else -0.55f; m.setScale(h, h); m.postTranslate(rect.left, rect.top + way * h * (t % 1000f)); stream.setLocalMatrix(m); hot.alpha = (255 * alpha.coerceIn(0f, 1f) * (0.44f + 0.12f * sin(t * 7f + rect.left))).toInt(); c.drawBitmap(glow, null, rect, hot)
    }

    companion object {
        private const val SMALL = 4; private const val PAD = 10; private const val MW = 14; private const val MH = 10
        /** Le centre des trois têtes dans l'image du cerbère, jusqu'où leur mouvement porte (en largeurs), et sa hauteur pour une largeur. */
        private val HU = floatArrayOf(0.150f, 0.520f, 0.850f); private val HV = floatArrayOf(0.450f, 0.400f, 0.450f); private const val REACH = 0.26f; private const val TALL = 1.065f
        /** La part du volcan, en haut, qui est de la flamme. */
        private const val CROWN = 0.30f
        /** Le film du cerbère : ses images, leur rythme, les colonnes de la planche, la marge autour de la bête et sous ses pieds. */
        private const val FILM = 80; private const val FPS = 20f; private const val COLS = 10; private const val ROOM = 1.215f; private const val UNDER = 0.027f
        /** Sous quelle hauteur de l'image chercher ce qui brûle et coule : la gueule de la grotte, les coulées du volcan. */
        private val GLOW = mapOf(Piece.KENNEL to 0.55f, Piece.GUARDIAN to 0.48f)
        private fun glowOf(b: Bitmap, from: Float): Bitmap {
            val w = b.width; val px = IntArray(w * b.height); b.getPixels(px, 0, w, 0, 0, w, b.height); val y0 = (from * b.height).toInt()
            for (i in px.indices) { val c = px[i]; val r = c shr 16 and 255; val g = c shr 8 and 255; val hot = if (i / w < y0) 0f else ((r - 170) / 60f).coerceIn(0f, 1f) * ((r - (c and 255) - 80) / 60f).coerceIn(0f, 1f) * ((g - 60) / 70f).coerceIn(0f, 1f); px[i] = ((c ushr 24) * hot).toInt() shl 24 }
            val full = Bitmap.createBitmap(px, w, b.height, Bitmap.Config.ARGB_8888); return full.extractAlpha()
        }
        /** La silhouette, floue et réduite. */
        private fun shadowOf(b: Bitmap): Bitmap {
            val w = b.width / SMALL; val h = b.height / SMALL; val small = Bitmap.createScaledBitmap(b, w, h, true); val off = IntArray(2)
            val soft = small.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(3.5f, BlurMaskFilter.Blur.NORMAL) }, off); val out = Bitmap.createBitmap(w + 2 * PAD, h + 2 * PAD, Bitmap.Config.ALPHA_8); Canvas(out).drawBitmap(soft, (PAD + off[0]).toFloat(), (PAD + off[1]).toFloat(), Paint()); return out
        }
        private val FACES = arrayOf(intArrayOf(R.drawable.vl_dog_0_yawn, R.drawable.vl_dog_0_snarl, R.drawable.vl_dog_0_blink), intArrayOf(R.drawable.vl_dog_1_yawn, R.drawable.vl_dog_1_snarl, R.drawable.vl_dog_1_blink), intArrayOf(R.drawable.vl_dog_2_yawn, R.drawable.vl_dog_2_snarl, R.drawable.vl_dog_2_blink))
        /** Le décor, réduit à ce que l'écran sait montrer. */
        fun ground(res: Resources, place: Place, wide: Boolean, px: Int): Bitmap = BitmapFactory.decodeResource(res, place.ground(wide), BitmapFactory.Options().apply { inScaled = false; inSampleSize = if (px < 700) 2 else 1 })
    }
}
