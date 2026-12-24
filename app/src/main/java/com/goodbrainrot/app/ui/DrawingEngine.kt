package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Le moteur de l'atelier de dessin.
//
// Une feuille est faite de deux couches de couleur (le pot de peinture dessous, la main dessus), chacune découpée en
// carreaux de TILE points ; un carreau jamais touché n'existe pas. Un geste ne modifie que ses carreaux, dont il garde
// l'état d'avant : c'est l'annulation, et c'est aussi ce que l'écran recharge à chaque image, rien d'autre. Un carreau
// n'est plus jamais modifié une fois le geste fini (le suivant en fait une copie) : on peut l'enregistrer en tâche de fond.
//
// Un trait se dépose d'abord sur des carreaux « frais », puis est posé d'un bloc sur l'état d'avant : un feutre reste
// égal sur toute sa longueur, et fonce quand on repasse avec un nouveau trait.
// ===========================================================================

internal const val TILE = 180
internal const val PAGE_SHORT = 1080
internal const val PAGE_LONG = 1440
/** Côté d'une case de la grille du pot de peinture. */
private const val CELL = 4

internal enum class DrawTool { CRAYON, FELT, PAINT, GLITTER, FILL, STAMP, ERASER }

/** Couleur « arc-en-ciel » : la teinte tourne le long du trait. */
internal const val RAINBOW_INK = 0

/** Largeurs des quatre points, en points de la feuille ; et taille d'un tampon neuf. */
internal val DRAW_SIZES = floatArrayOf(14f, 30f, 58f, 104f)
internal val STAMP_SIZES = floatArrayOf(140f, 220f, 330f, 480f)

/** Un tampon pas encore collé : on peut le déplacer, l'agrandir, le tourner. */
internal data class FloatingStamp(val key: String, val color: Int, val image: Bitmap, val x: Float, val y: Float, val size: Float, val angle: Float) {
    /** La poignée, au coin en bas à droite. */
    fun handle(): Pair<Float, Float> {
        val a = Math.toRadians(angle + 45.0); val r = size * 0.7071f
        return x + r * cos(a).toFloat() to y + r * sin(a).toFloat()
    }
    fun contains(px: Float, py: Float): Boolean = hypot(px - x, py - y) < size * 0.62f
    fun matrix() = Matrix().apply {
        val k = size / image.width
        setTranslate(-image.width / 2f, -image.height / 2f); postScale(k, k); postRotate(angle); postTranslate(x, y)
    }
}

/** Un geste : l'autre état de chacun de ses carreaux (l'ancien, puis le nouveau une fois annulé). */
private class Op {
    val cells = LinkedHashMap<Int, Bitmap?>()
    val bytes: Long get() = cells.values.sumOf { if (it == null) 0L else TILE * TILE * 4L }
}

/** Une couleur qui s'étend depuis le doigt : les carreaux d'avant, le temps de l'animation. */
internal class FillReveal(val x: Float, val y: Float, val before: Map<Int, Bitmap?>)

/** Un carreau vu d'une zone : [inside] sa part (null : aucune), [outside] le reste (null : le carreau est tout entier dedans). */
private class ZonePart(val inside: Bitmap?, val outside: Bitmap?)

private class Wet(val bitmap: Bitmap) { val canvas = Canvas(bitmap) }

/** Une feuille ouverte. [id] dit tout d'elle : sa date, son coloriage, son sens (voir DrawingStore). */
internal class DrawDoc(id: String, val land: Boolean, val page: ColouringPage?, dir: File?) {
    var id = id
        private set
    var dir = dir
        private set
    /** Cette feuille devient un nouveau dessin, [id], rangé à côté de l'ancien : plus rien n'écrit dans le dossier d'avant. */
    fun restart(id: String) { dir = dir?.let { File(it.parentFile, id) }; this.id = id }

    val w = if (land) PAGE_LONG else PAGE_SHORT
    val h = if (land) PAGE_SHORT else PAGE_LONG
    val cols = w / TILE
    private val rows = h / TILE
    val count = cols * rows

    /** Les deux couches : [FILL] (pot de peinture) et [INK] (la main, les tampons). */
    val layers = arrayOf(arrayOfNulls<Bitmap>(count), arrayOfNulls<Bitmap>(count))
    /** Lu au dessin : sa hausse redessine la feuille. */
    var frame by mutableIntStateOf(0)
    var ready by mutableStateOf(false)
    var lines: Bitmap? = null
    var zones: ByteArray? = null
    var floating by mutableStateOf<FloatingStamp?>(null)
    var reveal by mutableStateOf<FillReveal?>(null)

    /** Numéro de la version affichée, de la dernière confiée à l'enregistrement ; [deleted] : ne plus rien écrire. */
    var version = 0
        private set
    var queued = 0
    var deleted = false

    val isBlank: Boolean get() = layers.all { l -> l.all { it == null } }

    // --------------------------------------------------------------- gestes, annuler, refaire
    private val undone = ArrayDeque<Op>()
    private val done = ArrayDeque<Op>()
    private var op: Op? = null
    private var opTool = DrawTool.CRAYON
    private val canvases = HashMap<Int, Canvas>()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private fun touch(layer: Int, i: Int): Canvas {
        val key = layer * count + i
        canvases[key]?.let { return it }
        val cur = layers[layer][i]
        op!!.cells[key] = cur
        val b = cur?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888)
        layers[layer][i] = b
        return Canvas(b).also { canvases[key] = it }
    }

    private fun begin(tool: DrawTool) { if (op == null) { op = Op(); opTool = tool; reveal = null } }

    /** Le geste est fini (tous les doigts levés) : il devient annulable. */
    fun commit() {
        val o = op ?: return
        flush()
        op = null
        canvases.clear()
        for (x in wet) if (x != null) { x.bitmap.eraseColor(0); spare.add(x) }
        wet.fill(null)
        if (o.cells.isEmpty()) return
        done.addLast(o)
        undone.clear()
        var total = done.sumOf { it.bytes }
        while (done.size > 1 && total > HISTORY) total -= done.removeFirst().bytes
        changed()
    }

    private fun changed() { version++; frame++; canUndo = done.isNotEmpty() || floating != null; canRedo = undone.isNotEmpty() }

    private fun swap(o: Op) {
        for (e in o.cells) {
            val l = layers[e.key / count]; val i = e.key % count
            val now = l[i]; l[i] = e.value; e.setValue(now)
        }
    }

    fun undo() {
        if (op != null) return
        reveal = null
        if (floating != null) { floating = null; changed(); return }
        val o = done.removeLastOrNull() ?: return
        swap(o); undone.addLast(o); changed()
    }

    fun redo() {
        if (op != null || floating != null) return
        reveal = null
        val o = undone.removeLastOrNull() ?: return
        swap(o); done.addLast(o); changed()
    }

    /** Une feuille neuve (annulable). */
    fun clear() {
        if (op != null) return
        floating = null; reveal = null
        val o = Op()
        for (l in layers.indices) for (i in 0 until count) if (layers[l][i] != null) { o.cells[l * count + i] = layers[l][i]; layers[l][i] = null }
        op = o
        commit()
        changed()
    }

    // --------------------------------------------------------------- traits
    private val wet = arrayOfNulls<Wet>(count)
    private val spare = ArrayList<Wet>()
    private val dirty = RectF()
    private var opRainbow = false

    /** Commence un trait ; [lock] : il ne sortira pas de la zone du coloriage où il commence. Null : un autre outil est encore posé. */
    fun startStroke(tool: DrawTool, color: Int, size: Float, lock: Boolean, x: Float, y: Float, time: Long): InkStroke? {
        if (op != null && opTool != tool) return null
        begin(tool)
        return InkStroke(this, tool, color, size, if (lock) zoneAt(x, y) else -1, x, y, time)
    }

    /** Dessine [draw] (coordonnées de la feuille) sur les carreaux frais que touche le rectangle donné. */
    internal fun paint(l: Float, t: Float, r: Float, b: Float, zone: Int, draw: (Canvas) -> Unit) {
        if (op == null) return      // geste déjà rangé (l'appli s'est mise en pause, doigt encore posé) : la fin du trait ne compte pas
        if (r <= 0f || b <= 0f || l >= w || t >= h) return
        for (ty in tileRange(t, b, rows)) for (tx in tileRange(l, r, cols)) {
            val i = ty * cols + tx
            val part = if (zone >= 0) zonePart(zone, i) else null
            if (part != null && part.inside == null) continue
            val outside = part?.outside
            val c = wetCanvas(i)
            c.save()
            c.translate(-tx * TILE.toFloat(), -ty * TILE.toFloat())
            if (outside != null) c.saveLayer(l, t, r, b, null)
            draw(c)
            // (ce qui sort de la zone est gommé, plutôt que d'y garder le reste : un masque ne touche que ses points pleins)
            if (outside != null) c.drawBitmap(outside, tx * TILE.toFloat(), ty * TILE.toFloat(), ERASE)
            c.restoreToCount(1)
        }
        if (dirty.isEmpty) dirty.set(l, t, r, b) else dirty.union(l, t, r, b)
    }

    private fun tileRange(a: Float, b: Float, n: Int) = (a / TILE).toInt().coerceIn(0, n - 1)..(b / TILE).toInt().coerceIn(0, n - 1)

    private fun wetCanvas(i: Int): Canvas =
        (wet[i] ?: (spare.removeLastOrNull() ?: Wet(Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ARGB_8888))).also { wet[i] = it }).canvas

    /** Pose la peinture fraîche sur l'état d'avant, là où elle vient de changer. À appeler une fois par image. */
    fun flush() {
        if (dirty.isEmpty) return
        val erase = opTool == DrawTool.ERASER
        for (ty in tileRange(dirty.top, dirty.bottom, rows)) for (tx in tileRange(dirty.left, dirty.right, cols)) {
            val i = ty * cols + tx
            val fresh = wet[i]?.bitmap ?: continue
            for (layer in (if (erase) FILL..INK else INK..INK)) {
                val key = layer * count + i
                val o = op!!.cells
                val before = if (key in o) o[key] else layers[layer][i]
                if (erase && before == null) continue
                val c = touch(layer, i)
                c.save()
                c.clipRect(dirty.left - tx * TILE - 1, dirty.top - ty * TILE - 1, dirty.right - tx * TILE + 1, dirty.bottom - ty * TILE + 1)
                c.drawColor(0, PorterDuff.Mode.CLEAR)
                if (before != null) c.drawBitmap(before, 0f, 0f, null)
                c.drawBitmap(fresh, 0f, 0f, if (erase) ERASE else if (opTool == DrawTool.FELT) FELT_INK else null)
                c.restore()
            }
        }
        dirty.setEmpty()
        frame++
    }

    // --------------------------------------------------------------- zones d'un coloriage
    private val parts = HashMap<Int, ZonePart>()

    private fun zoneAt(x: Float, y: Float): Int {
        val z = zones ?: return -1
        return z[y.toInt().coerceIn(0, h - 1) * w + x.toInt().coerceIn(0, w - 1)].toInt() and 255
    }

    /** Ce que la zone [zone] occupe du carreau [i]. */
    private fun zonePart(zone: Int, i: Int): ZonePart {
        val key = zone * count + i
        parts[key]?.let { return it }
        if (parts.size > 120) parts.clear()
        val z = zones!!
        val x0 = i % cols * TILE; val y0 = i / cols * TILE; val id = zone.toByte()
        fun mask(inside: Boolean): Bitmap? {
            val out = Bitmap.createBitmap(TILE, TILE, Bitmap.Config.ALPHA_8)
            val row = out.rowBytes
            val a = ByteArray(row * TILE)
            var any = false
            for (y in 0 until TILE) { val from = (y0 + y) * w + x0; for (x in 0 until TILE) if ((z[from + x] == id) == inside) { a[y * row + x] = -1; any = true } }
            if (any) out.copyPixelsFromBuffer(ByteBuffer.wrap(a))
            return if (any) out else null
        }
        val inside = mask(true)
        return ZonePart(inside, if (inside == null) null else mask(false)).also { parts[key] = it }
    }

    // --------------------------------------------------------------- pot de peinture
    /** Remplit la zone touchée. Sur un trait : le trait change de couleur (feuille blanche) ou disparaît dessous (coloriage). */
    fun fill(x: Float, y: Float, color: Int) {
        if (op != null || x < 0 || y < 0 || x >= w || y >= h) return
        begin(DrawTool.FILL)
        val onInk = inkAt(x.toInt(), y.toInt())
        if (zones != null) {
            val zone = zoneAt(x, y)
            for (i in 0 until count) {
                val m = zonePart(zone, i).inside ?: continue
                pour(touch(FILL, i), i, m, 1f, color)
                if (onInk ushr 24 > 110 && layers[INK][i] != null) touch(INK, i).drawBitmap(m, 0f, 0f, ERASE)
            }
        } else fillFree(x.toInt(), y.toInt(), color, onInk)
        val o = op!!
        commit()
        reveal = FillReveal(x, y, HashMap(o.cells))
    }

    private fun inkAt(x: Int, y: Int): Int = layers[INK][y / TILE * cols + x / TILE]?.getPixel(x % TILE, y % TILE) ?: 0

    private fun fillFree(x: Int, y: Int, color: Int, seed: Int) {
        val gw = w / CELL; val gh = h / CELL; val per = TILE / CELL
        val argb = IntArray(gw * gh)
        val px = IntArray(TILE * TILE)
        for (i in 0 until count) {
            val b = layers[INK][i] ?: continue
            b.getPixels(px, 0, TILE, 0, 0, TILE, TILE)
            for (cy in 0 until per) for (cx in 0 until per) {
                // quatre points par case : le grain de la cire ne fait pas de trous dans le trait
                val o = cy * CELL * TILE + cx * CELL
                val s = intArrayOf(px[o], px[o + 2], px[o + 2 * TILE], px[o + 2 * TILE + 2])
                val a = s.sumOf { it ushr 24 } / 4
                val solid = s.maxByOrNull { it ushr 24 }!!
                argb[(i / cols * per + cy) * gw + i % cols * per + cx] = (a shl 24) or (solid and 0xFFFFFF)
            }
        }
        val wall = BooleanArray(gw * gh) { argb[it] ushr 24 > 70 }
        val at = y / CELL * gw + x / CELL
        val area = DrawingFill.region(wall, gw, gh, x / CELL, y / CELL)
        if (area != null) {
            val m = Bitmap.createBitmap(gw, gh, Bitmap.Config.ALPHA_8)
            val row = m.rowBytes
            val a = ByteArray(row * gh)
            for (k in area.indices) if (area[k]) a[k / gw * row + k % gw] = -1
            m.copyPixelsFromBuffer(ByteBuffer.wrap(a))
            for (i in 0 until count) {
                var any = false
                val from = i / cols * per * gw + i % cols * per
                loop@ for (cy in 0 until per) for (cx in 0 until per) if (area[from + cy * gw + cx]) { any = true; break@loop }
                if (any) pour(touch(FILL, i), i, m, CELL.toFloat(), color)
            }
            return
        }
        // on a touché un trait : il change de couleur, en gardant sa matière
        val ref = if (seed ushr 24 > 110) seed else argb[at]
        fun apart(p: Int) = abs((p shr 16 and 255) - (ref shr 16 and 255)) + abs((p shr 8 and 255) - (ref shr 8 and 255)) + abs((p and 255) - (ref and 255))
        val same = DrawingFill.grow(DrawingFill.flood(gw, gh, at) { it == at || wall[it] && apart(argb[it]) < 150 }, gw, gh, 1) { argb[it] ushr 24 > 0 }
        for (i in 0 until count) {
            val b = layers[INK][i] ?: continue
            b.getPixels(px, 0, TILE, 0, 0, TILE, TILE)
            var any = false
            val x0 = i % cols * TILE; val y0 = i / cols * TILE
            for (k in px.indices) {
                val p = px[k]
                if (p ushr 24 == 0) continue
                val gx = x0 + k % TILE; val gy = y0 + k / TILE
                if (!same[gy / CELL * gw + gx / CELL] || apart(p) >= 190) continue
                val to = if (color == RAINBOW_INK) hue((gx + gy) / 900f) else color
                fun mix(s: Int) = ((to shr s and 255) + (p shr s and 255) - (ref shr s and 255)).coerceIn(0, 255) shl s
                px[k] = (p and (255 shl 24)) or mix(16) or mix(8) or mix(0)
                any = true
            }
            if (any) { touch(INK, i); layers[INK][i]!!.setPixels(px, 0, TILE, 0, 0, TILE, TILE) }
        }
    }

    /** Verse la couleur dans un carreau à travers [mask] (grossi [k] fois), avec un léger grain de papier. */
    private fun pour(c: Canvas, i: Int, mask: Bitmap, k: Float, color: Int) {
        val x0 = i % cols * TILE.toFloat(); val y0 = i / cols * TILE.toFloat()
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        c.save()
        // (un masque à l'échelle 1 est celui du carreau ; un masque grossier couvre toute la feuille)
        val ox = if (k == 1f) x0 else 0f; val oy = if (k == 1f) y0 else 0f
        if (k != 1f) { c.translate(-x0, -y0); c.scale(k, k) }
        if (color == RAINBOW_INK) p.shader = LinearGradient(
            -ox / k, -oy / k, (w - ox) / k, (h - oy) / k,
            IntArray(8) { hue(it / 7f * 0.92f) }, null, Shader.TileMode.CLAMP
        ) else p.color = color
        c.drawBitmap(mask, 0f, 0f, p)
        p.shader = Grain.shader(Grain.sparse, -ox, -oy, 1f / k)
        // un voile clair, plus léger sur une couleur sombre où il ressort davantage
        val light = if (color == RAINBOW_INK) 1f else ((color shr 16 and 255) * 0.3f + (color shr 8 and 255) * 0.59f + (color and 255) * 0.11f) / 255f
        p.color = ((14 + 26 * light).toInt() shl 24) or 0xFFFFFF
        c.drawBitmap(mask, 0f, 0f, p)
        c.restore()
    }

    // --------------------------------------------------------------- tampons
    fun float(s: FloatingStamp?) { reveal = null; floating = s; canUndo = done.isNotEmpty() || s != null }

    /** Colle le tampon en attente. */
    fun bake() {
        val s = floating ?: return
        if (op != null) return
        floating = null
        begin(DrawTool.STAMP)
        val r = s.size * 0.71f
        val m = s.matrix()
        for (ty in tileRange(s.y - r, s.y + r, rows)) for (tx in tileRange(s.x - r, s.x + r, cols)) touch(INK, ty * cols + tx).let { c ->
            c.save(); c.translate(-tx * TILE.toFloat(), -ty * TILE.toFloat()); c.drawBitmap(s.image, m, SMOOTH); c.restore()
        }
        commit()
    }

    companion object {
        const val FILL = 0
        const val INK = 1
        /** Mémoire donnée aux annulations : de 32 à 96 Mo selon l'appareil. */
        private val HISTORY = (Runtime.getRuntime().maxMemory() / 4).coerceIn(32L shl 20, 96L shl 20)
        private val ERASE = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        private val FELT_INK = Paint().apply { alpha = 208 }
        val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }
}

/** Une teinte de l'arc-en-ciel ; [t] : un tour complet de 0 à 1. */
internal fun hue(t: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf((t - kotlin.math.floor(t)) * 360f, 0.78f, 0.97f))

/** Éclaircit ([k] > 0) ou fonce ([k] < 0) une couleur. */
private fun shade(c: Int, k: Float): Int {
    fun f(s: Int): Int { val v = c shr s and 255; return (if (k >= 0) v + (255 - v) * k else v * (1 + k)).toInt().coerceIn(0, 255) shl s }
    return (255 shl 24) or f(16) or f(8) or f(0)
}

/** Le grain du papier, où la cire accroche : deux textures répétables, une serrée et une clairsemée. */
internal object Grain {
    private const val N = 256
    private val noise: FloatArray by lazy {
        val rnd = Random(7)
        fun lattice(n: Int) = FloatArray(n * n) { rnd.nextFloat() }.let { g ->
            { x: Int, y: Int ->
                val fx = x * n / N.toFloat(); val fy = y * n / N.toFloat()
                val x0 = fx.toInt(); val y0 = fy.toInt(); val u = fx - x0; val v = fy - y0
                fun at(a: Int, b: Int) = g[(b % n) * n + a % n]
                (at(x0, y0) * (1 - u) + at(x0 + 1, y0) * u) * (1 - v) + (at(x0, y0 + 1) * (1 - u) + at(x0 + 1, y0 + 1) * u) * v
            }
        }
        val big = lattice(48); val fine = lattice(100)
        FloatArray(N * N) { val x = it % N; val y = it / N; 0.50f * big(x, y) + 0.38f * fine(x, y) + 0.12f * rnd.nextFloat() }
    }

    private fun texture(cut: Float): Bitmap {
        val b = Bitmap.createBitmap(N, N, Bitmap.Config.ALPHA_8)
        val row = b.rowBytes
        val a = ByteArray(row * N)
        for (y in 0 until N) for (x in 0 until N) a[y * row + x] = (((noise[y * N + x] - cut) / 0.10f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
        b.copyPixelsFromBuffer(ByteBuffer.wrap(a))
        return b
    }

    val dense: Bitmap by lazy { texture(0.375f) }
    val sparse: Bitmap by lazy { texture(0.54f) }

    fun shader(texture: Bitmap, dx: Float, dy: Float, scale: Float = 1f): Shader =
        BitmapShader(texture, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(dx, dy) }) }
}

/** Un trait en cours, sous un doigt. Les points reçus sont lissés, puis déposés par petits pas ; la largeur suit la vitesse. */
internal class InkStroke(
    private val doc: DrawDoc, private val tool: DrawTool, private val color: Int, size: Float, private val zone: Int, x: Float, y: Float, time: Long
) {
    private val rnd = Random(time)
    private val base = size * when (tool) { DrawTool.FELT -> 0.85f; DrawTool.PAINT -> 1.35f; DrawTool.GLITTER -> 1.25f; DrawTool.ERASER -> 1.6f; else -> 1.05f }
    private val hue0 = rnd.nextFloat()
    private var lastX = x; private var lastY = y; private var lastT = time
    private var midX = x; private var midY = y
    private var speed = 0f       // points de la feuille par milliseconde
    private var dirX = 0f; private var dirY = 0f
    private var width = base * (if (tool == DrawTool.PAINT) 0.75f else 1f)
    private var run = 0f
    private var normX = 0f; private var normY = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE; color = this@InkStroke.color }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dx = rnd.nextInt(256).toFloat(); private val dy = rnd.nextInt(256).toFloat()
    private val sparse = if (tool == DrawTool.CRAYON || tool == DrawTool.GLITTER) Grain.shader(Grain.sparse, dx, dy) else null
    private val dense = if (tool == DrawTool.CRAYON) Grain.shader(Grain.dense, dx, dy) else null

    // les poils du pinceau : leur place, leur ton, et la vitesse à laquelle ils ne touchent plus le papier
    private val hairs = if (tool == DrawTool.PAINT) 13 else 0
    private val hairAt = FloatArray(hairs) { (it + 0.5f) / hairs * 2f - 1f + (rnd.nextFloat() - 0.5f) * 0.10f }
    private val hairTone = FloatArray(hairs) { (rnd.nextFloat() - 0.45f) * 0.34f }
    private val hairDry = FloatArray(hairs) { 1.6f + rnd.nextFloat() * 5f }

    // les paillettes d'un pas : x, y, taille (négative : une étincelle), angle
    private val flecks = FloatArray(4 * 64)
    private val fleckTint = IntArray(64)
    private var fleckN = 0
    private var owed = 0f

    init { step(x, y, x + 0.1f, y); if (tool == DrawTool.GLITTER) { owed = base * 0.25f; step(x, y, x + 0.1f, y) } }

    fun add(x: Float, y: Float, time: Long) {
        val d = hypot(x - lastX, y - lastY)
        if (d < 1.5f) return
        val dt = max(1L, time - lastT)
        speed += (d / dt - speed) * 0.35f
        dirX = (x - lastX) / d; dirY = (y - lastY) / d
        val mx = (lastX + x) / 2f; val my = (lastY + y) / 2f
        curve(midX, midY, lastX, lastY, mx, my)
        midX = mx; midY = my; lastX = x; lastY = y; lastT = time
    }

    fun end() {
        if (run < 1f) return
        curve(midX, midY, (midX + lastX) / 2f, (midY + lastY) / 2f, lastX, lastY)
        if (tool != DrawTool.PAINT) return
        // le pinceau se relève : la pointe s'effile dans l'élan
        val reach = min(base * 1.1f, speed * 26f)
        val n = 7
        if (reach > 4f) for (i in 0 until n) {
            width *= 0.80f
            step(lastX + dirX * reach * i / n, lastY + dirY * reach * i / n, lastX + dirX * reach * (i + 1) / n, lastY + dirY * reach * (i + 1) / n, false)
        }
    }

    private fun curve(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) {
        val len = hypot(cx - x0, cy - y0) + hypot(x1 - cx, y1 - cy)
        if (len < 0.2f) return
        val n = ceil(len / max(3f, width * 0.16f)).toInt().coerceIn(1, 80)
        var px = x0; var py = y0
        for (i in 1..n) {
            val t = i / n.toFloat(); val u = 1 - t
            val x = u * u * x0 + 2 * u * t * cx + t * t * x1; val y = u * u * y0 + 2 * u * t * cy + t * t * y1
            step(px, py, x, y)
            px = x; py = y
        }
    }

    private fun step(x0: Float, y0: Float, x1: Float, y1: Float, follow: Boolean = true) {
        val len = hypot(x1 - x0, y1 - y0)
        run += len
        val fast = (speed / 5f).coerceIn(0f, 1f)
        if (follow) {
            val goal = base * when (tool) { DrawTool.CRAYON -> 1.12f - 0.34f * fast; DrawTool.PAINT -> 1.22f - 0.80f * fast; DrawTool.FELT -> 1.03f - 0.10f * fast; else -> 1f }
            width += (goal - width) * (len / (len + base * 0.9f))
        }
        val tint = if (color == RAINBOW_INK) hue(hue0 + run / 1100f) else color
        // la perpendiculaire au trait, qui ne se retourne jamais d'un coup
        var nx = -(y1 - y0) / max(len, 0.01f); var ny = (x1 - x0) / max(len, 0.01f)
        if (nx * normX + ny * normY < 0f) { nx = -nx; ny = -ny }
        val ox = if (normX == 0f && normY == 0f) nx else normX; val oy = if (normX == 0f && normY == 0f) ny else normY
        if (tool == DrawTool.GLITTER) scatter(x0, y0, x1, y1, len, tint)
        val pad = width * (if (tool == DrawTool.GLITTER) 0.85f else 0.62f) + 6f
        doc.paint(min(x0, x1) - pad, min(y0, y1) - pad, max(x0, x1) + pad, max(y0, y1) + pad, zone) { c ->
            line.color = tint
            when (tool) {
                DrawTool.CRAYON -> {
                    // le bord accroche moins que le milieu
                    line.shader = sparse; line.strokeWidth = width; c.drawLine(x0, y0, x1, y1, line)
                    line.shader = dense; line.strokeWidth = width * 0.76f; c.drawLine(x0, y0, x1, y1, line)
                }
                DrawTool.PAINT -> {
                    // le premier contact est un rond ; ensuite, rien que les poils, qui se touchent et gardent chacun leur ton
                    if (run < 1f) { dot.color = tint; c.drawCircle(x0, y0, width * 0.46f, dot) }
                    val half = width * 0.46f
                    line.strokeWidth = max(1.4f, width / hairs * 1.35f)
                    for (k in 0 until hairs) {
                        if (speed > hairDry[k] && abs(hairAt[k]) > 0.3f) continue
                        line.color = shade(tint, hairTone[k])
                        val o = hairAt[k] * half
                        c.drawLine(x0 + ox * o, y0 + oy * o, x1 + nx * o, y1 + ny * o, line)
                    }
                }
                DrawTool.GLITTER -> {
                    line.color = shade(tint, 0.25f); line.shader = sparse; line.strokeWidth = width * 0.82f; c.drawLine(x0, y0, x1, y1, line)
                    for (k in 0 until fleckN) fleck(c, k)
                }
                else -> { line.strokeWidth = width; c.drawLine(x0, y0, x1, y1, line) }
            }
        }
        normX = nx; normY = ny
    }

    /** Tire au sort les paillettes de ce pas, serrées au milieu du trait. */
    private fun scatter(x0: Float, y0: Float, x1: Float, y1: Float, len: Float, tint: Int) {
        owed += len * (0.45f + width * 0.006f) + 0.02f
        fleckN = min(64, owed.toInt()); owed -= owed.toInt()
        for (k in 0 until fleckN) {
            val t = rnd.nextFloat(); val a = rnd.nextFloat() * 6.283f
            val r = width * 0.60f * (rnd.nextFloat() + rnd.nextFloat()) / 1.6f
            val o = k * 4
            flecks[o] = x0 + (x1 - x0) * t + cos(a) * r; flecks[o + 1] = y0 + (y1 - y0) * t + sin(a) * r
            val star = rnd.nextInt(26) == 0
            flecks[o + 2] = if (star) -(7f + width * 0.13f) * (0.7f + rnd.nextFloat() * 0.6f) else 1.8f + rnd.nextFloat() * (1.8f + width * 0.022f)
            flecks[o + 3] = rnd.nextFloat() * 90f
            fleckTint[k] = if (star) (if (rnd.nextBoolean()) GOLD else shade(tint, 0.72f)) else when (rnd.nextInt(8)) { 0, 1 -> shade(tint, -0.28f); 2, 3 -> tint; 4, 5 -> shade(tint, 0.55f); 6 -> WHITE; else -> hue(rnd.nextFloat()) }
        }
    }

    private fun fleck(c: Canvas, k: Int) {
        val o = k * 4; val s = flecks[o + 2]
        dot.color = fleckTint[k]
        c.save(); c.translate(flecks[o], flecks[o + 1])
        if (s > 0) { c.rotate(flecks[o + 3]); c.drawRect(-s, -s, s, s, dot) } else { c.scale(-s, -s); c.drawPath(SPARK, dot) }
        c.restore()
    }

    private companion object {
        const val WHITE = -1
        const val GOLD = 0xFFFFD75E.toInt()
        /** Étincelle à quatre branches, rayon 1. */
        val SPARK = Path().apply {
            for (k in 0 until 8) {
                val a = k * Math.PI / 4; val r = if (k % 2 == 0) 1.0 else 0.26
                val x = (r * cos(a)).toFloat(); val y = (r * sin(a)).toFloat()
                if (k == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}
