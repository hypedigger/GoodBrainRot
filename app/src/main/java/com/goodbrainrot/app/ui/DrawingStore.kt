package com.goodbrainrot.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.goodbrainrot.app.data.ChildData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

internal const val PAPER_ARGB = 0xFFFFFDF6.toInt()
internal const val INK_ARGB = 0xFF3D3550.toInt()

/** Un dessin rangé : sa miniature, et la date de sa dernière retouche. */
internal class SavedDrawing(val id: String, val thumb: File, val at: Long)

/**
 * Les dessins d'un enfant, dans l'espace privé de l'appli : un dossier par dessin, avec ses deux couches et sa miniature.
 * Le nom du dossier dit tout le reste : « date _ coloriage (ou blank) _ p|l » (feuille haute ou large). Tout s'écrit et
 * se relit dans l'ordre, sur un seul fil : rouvrir un dessin qu'on vient de fermer attend la fin de son enregistrement.
 */
internal object DrawingStore {
    private const val BLANK = "blank"
    private val LAYER_FILES = arrayOf("fill.png", "ink.png")
    private const val THUMB = "thumb.jpg"
    private const val THUMB_SHORT = 360
    private const val AUTOSAVE_MS = 1500L

    private val io = Executors.newSingleThreadExecutor { Thread(it, "drawings") }.asCoroutineDispatcher()
    // (pas la portée d'un écran : un enregistrement va au bout même si l'on quitte l'atelier)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null

    /** Augmente quand la liste change. */
    val version = mutableIntStateOf(0)
    /** Le dernier enregistrement a échoué (mémoire de l'appareil pleine). */
    val full = mutableStateOf(false)

    private fun root(): File? = ChildData.folder("drawings")

    fun newId(page: ColouringPage?, land: Boolean): String = "${System.currentTimeMillis()}_${page?.key ?: BLANK}_${if (land) "l" else "p"}"

    /**
     * Ouvre la feuille [id], neuve ou déjà enregistrée ; elle se remplit en tâche de fond. Null : nom illisible. Un dessin
     * qu'on n'a pas pu relire en entier (mémoire pleine, fichier abîmé) n'est jamais réécrit : la feuille repart à neuf sous
     * un autre nom, l'ancien reste dans la galerie, et [onRestart] est prévenu.
     */
    fun open(id: String, onRestart: (DrawDoc) -> Unit = {}): DrawDoc? {
        val parts = id.split('_')
        if (parts.size != 3 || parts[0].toLongOrNull() == null) return null
        val page = if (parts[1] == BLANK) null else (colouringPage(parts[1]) ?: return null)
        val doc = DrawDoc(id, parts[2] == "l", page, root()?.let { File(it, id) })
        scope.launch {
            if (!withContext(io) { fill(doc) }) { doc.restart(newId(page, doc.land)); onRestart(doc) }
            doc.ready = true
            doc.frame++
        }
        return doc
    }

    /** Le trait du coloriage et les deux couches ; faux, et des couches vides, si le dessin n'a pas pu être relu en entier. */
    private fun fill(doc: DrawDoc): Boolean {
        fun art() { doc.page?.let { doc.lines = it.drawLines(doc.w, doc.h); doc.zones = it.drawZones(doc.w, doc.h) } }
        val whole = try {
            art()
            LAYER_FILES.indices.all { l -> doc.dir.let { it == null || read(File(it, LAYER_FILES[l]), doc, l) } }
        } catch (_: OutOfMemoryError) { false }
        if (whole) return true
        Log.w("Drawings", "${doc.id} not read back: kept as it is, new sheet")
        for (l in doc.layers) l.fill(null)
        if (doc.zones == null) try { art() } catch (_: OutOfMemoryError) { }
        return false
    }

    private fun read(f: File, doc: DrawDoc, layer: Int): Boolean {
        if (!f.exists()) return true
        val all = BitmapFactory.decodeFile(f.path) ?: return false
        if (all.width != doc.w || all.height != doc.h) return false
        val px = IntArray(TILE * TILE)
        for (i in 0 until doc.count) {
            all.getPixels(px, 0, TILE, i % doc.cols * TILE, i / doc.cols * TILE, TILE, TILE)
            if (px.any { it != 0 }) doc.layers[layer][i] = Bitmap.createBitmap(px, TILE, TILE, Bitmap.Config.ARGB_8888)
        }
        all.recycle()
        return true
    }

    /** Enregistre un peu après le dernier geste. */
    fun saveSoon(doc: DrawDoc) {
        pending?.cancel()
        pending = scope.launch { delay(AUTOSAVE_MS); save(doc) }
    }

    /** Enregistre maintenant (en tâche de fond) ce qui a changé. Une feuille redevenue blanche n'est pas gardée. */
    fun save(doc: DrawDoc) {
        val dir = doc.dir ?: return
        if (!doc.ready || doc.deleted || doc.version == doc.queued) return
        val before = doc.queued
        doc.queued = doc.version
        val layers = doc.layers.map { it.clone() }
        val blank = doc.isBlank
        scope.launch {
            val ok = withContext(io) {
                if (doc.deleted) true
                else if (blank) { dir.deleteRecursively(); true }
                else try { write(doc, layers, dir); true } catch (e: IOException) { Log.w("Drawings", "not saved", e); false } catch (e: OutOfMemoryError) { false }
            }
            if (!ok) doc.queued = before.coerceAtMost(doc.version - 1)
            full.value = !ok
            version.intValue++
        }
    }

    private fun write(doc: DrawDoc, layers: List<Array<Bitmap?>>, dir: File) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("mkdirs")
        for (l in layers.indices) {
            val f = File(dir, LAYER_FILES[l])
            if (layers[l].all { it == null }) { f.delete(); continue }
            val all = Bitmap.createBitmap(doc.w, doc.h, Bitmap.Config.ARGB_8888)
            Canvas(all).let { c -> tiles(doc, layers[l]) { b, x, y -> c.drawBitmap(b, x, y, null) } }
            put(f, all, Bitmap.CompressFormat.PNG, 100)
            all.recycle()
        }
        val k = THUMB_SHORT / PAGE_SHORT.toFloat()
        val small = Bitmap.createBitmap((doc.w * k).toInt(), (doc.h * k).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(small)
        c.drawColor(PAPER_ARGB)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        for (l in layers) tiles(doc, l) { b, x, y -> c.drawBitmap(b, null, RectF(x * k, y * k, (x + TILE) * k, (y + TILE) * k), p) }
        doc.lines?.let { c.drawBitmap(it, null, RectF(0f, 0f, small.width.toFloat(), small.height.toFloat()), Paint(p).apply { color = INK_ARGB }) }
        put(File(dir, THUMB), small, Bitmap.CompressFormat.JPEG, 88)
        small.recycle()
    }

    private inline fun tiles(doc: DrawDoc, layer: Array<Bitmap?>, draw: (Bitmap, Float, Float) -> Unit) {
        for (i in layer.indices) layer[i]?.let { draw(it, (i % doc.cols * TILE).toFloat(), (i / doc.cols * TILE).toFloat()) }
    }

    /** Écrit à côté, puis remplace d'un coup : une coupure ne laisse jamais une image à moitié écrite. */
    private fun put(f: File, b: Bitmap, format: Bitmap.CompressFormat, quality: Int) {
        val tmp = File(f.path + ".tmp")
        try {
            tmp.outputStream().use { if (!b.compress(format, quality, it)) throw IOException("compress"); it.fd.sync() }
            if (!tmp.renameTo(f)) throw IOException("rename")
        } finally { tmp.delete() }
    }

    /** Les dessins de l'enfant actif, le dernier retouché d'abord. */
    suspend fun list(): List<SavedDrawing> {
        val dir = root() ?: return emptyList()
        return withContext(io) {
            (dir.listFiles() ?: emptyArray()).mapNotNull { d -> File(d, THUMB).takeIf { it.exists() }?.let { SavedDrawing(d.name, it, it.lastModified()) } }
                .sortedByDescending { it.at }
        }
    }

    fun delete(id: String) {
        val dir = File(root() ?: return, id)
        Atelier.forget(id)
        scope.launch { withContext(io) { dir.deleteRecursively() }; full.value = false; version.intValue++ }
    }

    // --------------------------------------------------------------- miniatures
    private val thumbs = LruCache<String, ImageBitmap>(40)
    private fun key(d: SavedDrawing) = "${d.id}/${d.at}"
    fun cached(d: SavedDrawing): ImageBitmap? = thumbs.get(key(d))
    suspend fun thumb(d: SavedDrawing): ImageBitmap? = cached(d) ?: withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(d.thumb.path)?.asImageBitmap()?.also { thumbs.put(key(d), it) }
    }

    private val pages = HashMap<String, ImageBitmap>()
    fun cachedPage(p: ColouringPage, land: Boolean): ImageBitmap? = pages["${p.key}$land"]
    /** Le trait d'un coloriage, en petit. */
    suspend fun pageThumb(p: ColouringPage, land: Boolean): ImageBitmap = cachedPage(p, land) ?: withContext(Dispatchers.Default) {
        (if (land) p.drawLines(400, 300) else p.drawLines(300, 400)).asImageBitmap()
    }.also { pages["${p.key}$land"] = it }
}
