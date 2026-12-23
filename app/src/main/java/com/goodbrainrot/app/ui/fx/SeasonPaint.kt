package com.goodbrainrot.app.ui.fx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import java.io.File

/**
 * Repeint un décor au crayon aux couleurs de la saison, sans nouvelle image : seuls les verts changent (collines, arbres,
 * buissons), avec les coups de crayon du dessin. Automne : rouille, orange et or ; hiver : neige bleutée ; printemps : vert
 * tendre piqué de fleurs. L'été, c'est le dessin d'origine. Le ciel, l'arc-en-ciel et les maisons ne bougent pas.
 */
internal object SeasonPaint {
    private val done = LruCache<Long, Bitmap>(2)
    private fun key(id: Int, s: Season) = id.toLong() * 8 + s.ordinal
    fun ready(id: Int, s: Season): Bitmap? = done.get(key(id, s))

    /** Déjà repeint, en mémoire ou gardé sur le téléphone lors d'une ouverture précédente : le menu s'ouvre à la bonne couleur. */
    fun ready(ctx: Context, id: Int, s: Season): Bitmap? = ready(id, s) ?: try {
        file(ctx, id, s).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }?.also { done.put(key(id, s), it) }
    } catch (_: Throwable) { null }
    fun kept(ctx: Context, id: Int, s: Season) = file(ctx, id, s).isFile

    /** Un dossier par version de l'appli (les décors peuvent changer) ; c'est du cache, le téléphone peut le vider. */
    private fun file(ctx: Context, id: Int, s: Season) =
        File(ctx.cacheDir, "seasons/${com.goodbrainrot.app.BuildConfig.VERSION_CODE}/${ctx.resources.getResourceEntryName(id)}_${s.name}.webp")
    @Suppress("DEPRECATION")
    fun keep(ctx: Context, id: Int, s: Season, b: Bitmap) {
        try {
            val f = file(ctx, id, s); if (f.isFile) return
            val dir = f.parentFile!!; dir.mkdirs()
            dir.parentFile?.listFiles()?.forEach { if (it.name != dir.name) it.deleteRecursively() }
            val tmp = File(dir, f.name + ".tmp")
            tmp.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP, 92, it) }
            tmp.renameTo(f)
        } catch (_: Throwable) {}        // plus de place : on repeindra
    }

    /** [land] : hauteur (fraction de l'image) où commencent les collines ; [night] : décor du soir, neige lavande. */
    suspend fun paint(id: Int, src: Bitmap, s: Season, land: Float, night: Boolean, quiet: Boolean = false): Bitmap? {
        if (s == Season.SUMMER) return null
        ready(id, s)?.let { return it }
        return try {
            val w = src.width; val h = src.height
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            if (quiet) for (y in 0 until h step 40) { strip(src, out, y, min(h, y + 40), s, land, night); kotlinx.coroutines.yield() }
            else coroutineScope {
                val rows = (h + STRIPS - 1) / STRIPS
                (0 until STRIPS).map { k -> async(Dispatchers.Default) { strip(src, out, k * rows, min(h, (k + 1) * rows), s, land, night) } }.awaitAll()
            }
            if (!quiet) done.put(key(id, s), out)
            out
        } catch (e: OutOfMemoryError) { null }        // tant pis : le décor garde ses couleurs
    }

    private const val STRIPS = 4
    private fun smooth(t: Float): Float { val s = t.coerceIn(0f, 1f); return s * s * (3f - 2f * s) }
    private fun one(t: Float) = if (t < 0f) 0f else if (t > 1f) 1f else t
    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun hash(x: Int, y: Int, q: Int): Float { var n = x * 374761393 + y * 668265263 + q * 1274126177; n = (n xor (n ushr 13)) * 1103515245; return ((n xor (n ushr 16)) and 0xFFFF) / 65535f }

    private fun strip(src: Bitmap, dst: Bitmap, y0: Int, y1: Int, s: Season, land: Float, night: Boolean) {
        if (y1 <= y0) return
        val w = src.width; val h = src.height
        val px = IntArray(w)
        val cell = max(16, min(w, h) / 30)
        for (y in y0 until y1) {
            src.getPixels(px, 0, w, 0, y, w, 1)
            val v = y / h.toFloat()
            val zone = smooth((v - (land - 0.34f)) / 0.06f)
            if (zone > 0f) {
                val below = smooth((v - land + 0.02f) / 0.06f)
                val tree = 1f - smooth((v - land + 0.01f) / 0.05f)
                val limit = mix(196f, 226f, below)      // au-dessus des collines, seul un arbre est aussi sombre : le ciel verdâtre reste du ciel
                val cy = y / cell
                for (x in 0 until w) {
                    val c = px[x]
                    val r = ((c shr 16) and 255).toFloat(); val g = ((c shr 8) and 255).toFloat(); val b = (c and 255).toFloat()
                    val lum = (r * 77f + g * 151f + b * 28f) / 256f
                    var k = one((min(g - r + 12f, g - b) - 10f) / 16f) * one((limit - lum) / 14f + 0.5f) * zone
                    if (s == Season.WINTER && below > 0f) {
                        k = max(k, one((b - g + 8f) / 30f) * below * 0.62f)                                        // collines bleues, violettes
                        k = max(k, one((g - b - 58f) / 34f) * one((g - 120f) / 40f) * below * 0.8f)              // champ de blé
                    }
                    if (k <= 0.004f) continue
                    var or: Float; var og: Float; var ob: Float
                    when (s) {
                        Season.WINTER -> {
                            val t = sqrt(one((lum - 62f) / 140f))
                            or = mix(98f, if (night) 228f else 250f, t) * 0.87f + r * 0.13f
                            og = mix(130f, if (night) 226f else 253f, t) * 0.87f + g * 0.13f
                            ob = mix(184f, if (night) 250f else 255f, t) * 0.87f + b * 0.13f
                        }
                        Season.AUTUMN -> {
                            val m = one((r - b + 30f) / 95f)
                            if (m < 0.5f) { val q = m * 2f; or = mix(212f, 238f, q); og = mix(112f, 146f, q); ob = mix(70f, 66f, q) }
                            else { val q = m * 2f - 1f; or = mix(238f, 249f, q); og = mix(146f, 205f, q); ob = mix(66f, 104f, q) }
                            val sh = lum / 176f; val lo = min(sh, 1f); val hi = one(sh - 1f) * 0.9f
                            or = mix(or * lo, 255f, hi); og = mix(og * lo, 255f, hi); ob = mix(ob * lo, 255f, hi)
                        }
                        else -> {
                            or = r * 0.97f; og = min(255f, g * 1.05f); ob = b * 0.84f
                            val cx = x / cell
                            if (hash(cx, cy, 4) < 0.26f + 0.64f * tree) {
                                val dx = x - (cx + 0.25f + 0.5f * hash(cx, cy, 1)) * cell; val dy = y - (cy + 0.25f + 0.5f * hash(cx, cy, 2)) * cell
                                val rad = cell * (0.1f + 0.15f * hash(cx, cy, 3))
                                val f = one(rad - sqrt(dx * dx + dy * dy) + 0.5f) * 0.92f
                                if (f > 0f) { val pink = hash(cx, cy, 5) < 0.55f; or = mix(or, 255f, f); og = mix(og, if (pink) 172f else 246f, f); ob = mix(ob, if (pink) 202f else 250f, f) }
                            }
                        }
                    }
                    px[x] = (0xFF shl 24) or (mix(r, or, k).toInt() shl 16) or (mix(g, og, k).toInt() shl 8) or mix(b, ob, k).toInt()
                }
            }
            dst.setPixels(px, 0, w, 0, y, w, 1)
        }
    }
}
