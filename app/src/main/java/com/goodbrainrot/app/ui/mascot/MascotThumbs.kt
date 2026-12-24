package com.goodbrainrot.app.ui.mascot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.goodbrainrot.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.tan

/**
 * Le portrait de la mascotte dans chacun de ses costumes, photographié par le même rendu 3D, hors de l'écran, une seule
 * fois : les images sont gardées dans le cache de l'appli (une version de l'appli = un jeu d'images).
 */
internal object MascotThumbs {
    private const val SIDE = 240
    private val once = Mutex()
    val images = mutableStateMapOf<Costume, ImageBitmap>()

    suspend fun load(context: Context) = once.withLock {
        val todo = Costume.entries.filter { it != Costume.PARTY && it !in images }
        if (todo.isEmpty()) return@withLock
        val dir = File(context.cacheDir, "mascot_${BuildConfig.VERSION_NAME}_3")
        val missing = ArrayList<Costume>()
        for (c in todo) {
            val b = withContext(Dispatchers.IO) { File(dir, "${c.name}.png").takeIf { it.length() > 0 }?.let { BitmapFactory.decodeFile(it.path) } }
            if (b != null) images[c] = b.asImageBitmap() else missing.add(c)
        }
        if (missing.isNotEmpty()) withContext(Dispatchers.Default.limitedParallelism(1)) { dir.mkdirs(); for (c in missing) shoot(c)?.let { b -> withContext(Dispatchers.Main) { images[c] = b.asImageBitmap() }
            try { File(dir, "${c.name}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) { } } }
    }

    /** Une photo : ce qu'elle porte ([dress]), la hauteur de scène cadrée, sa taille, et le décor autour ([around]). */
    class Shot(val tall: Float = 3.14f, val scale: Float = 1f, val around: (MascotGl, FloatArray, Float, Float, Float) -> Unit = { _, _, _, _, _ -> }, val dress: (Mascot) -> Unit)

    /** Le portrait [id] d'un jeu, gardé lui aussi dans le cache ; [meshes] : les pièces à sculpter d'abord. */
    suspend fun portrait(context: Context, id: String, meshes: List<String>, shot: Shot): ImageBitmap? = once.withLock {
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            val file = File(File(context.cacheDir, "mascot_${BuildConfig.VERSION_NAME}_3").also { it.mkdirs() }, "$id.png")
            val kept = if (file.length() > 0) BitmapFactory.decodeFile(file.path) else null
            (kept ?: if (!sculpted(meshes)) null else try { draw(shot) } catch (e: Exception) { Log.w("Mascot", "portrait $id", e); null }?.also { b ->
                try { file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) { }
            })?.asImageBitmap()
        }
    }

    /** Les maillages d'abord, sans tenir de contexte graphique pendant leur calcul. */
    private suspend fun sculpted(more: List<String>): Boolean {
        val names = listOf(MascotDraw.QUAD, MascotDraw.BODY_SMALL, MascotDraw.ARM, MascotDraw.LEG, MascotDraw.SHOE) + more
        var wait = 400
        while (names.count { MascotMeshes.get(it) == null } > 0) { if (wait-- == 0) return false; delay(50) }
        return true
    }

    private suspend fun shoot(c: Costume): Bitmap? {
        if (!sculpted((if (c.solid) listOf(MascotDraw.COSTUME + c.name) else emptyList()) + (if (c.glass) listOf(MascotDraw.GLASS + c.name) else emptyList()))) return null
        return try { draw(Shot { it.costume = c }) } catch (e: Exception) { Log.w("Mascot", "portrait", e); null }
    }

    private fun draw(shot: Shot): Bitmap? {
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2)
        if (!EGL14.eglInitialize(d, v, 0, v, 1)) return null
        val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        EGL14.eglChooseConfig(d, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0)
        val config = cfg[0] ?: return null
        val px = SIDE * 2                                 // deux fois trop grand, puis réduit : des bords lisses partout
        val ctx = EGL14.eglCreateContext(d, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        val surf = EGL14.eglCreatePbufferSurface(d, config, intArrayOf(EGL14.EGL_WIDTH, px, EGL14.EGL_HEIGHT, px, EGL14.EGL_NONE), 0)
        try {
            if (!EGL14.eglMakeCurrent(d, surf, surf, ctx)) return null
            val gl = MascotGl(); gl.create(); if (gl.failed) return null
            val m = Mascot(2).also { shot.dress(it); it.presence = 1f; it.enter() }
            repeat(150) { m.look(-0.15f, 0.1f); m.update(1f / 60f) }
            val vp = FloatArray(16); val tall = shot.tall; val fov = 0.40f; val dist = tall / 2f / tan(fov / 2f); val mid = tall / 2f - 0.13f; val ex = -dist * 0.22f
            MascotDraw.camera(vp, fov, 1f, ex, mid + dist * 0.09f, dist * 0.975f, 0f, mid, 0f)
            GLES20.glViewport(0, 0, px, px); GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glDepthMask(true)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            val own = vp.copyOf(); val k = shot.scale; MascotDraw.scale(own, k)
            gl.draw(m, own, ex / k, (mid + dist * 0.09f) / k, dist * 0.975f / k, tall / px * 1.25f / k, false)
            shot.around(gl, vp, ex, mid + dist * 0.09f, dist * 0.975f)
            val buf = ByteBuffer.allocateDirect(px * px * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, px, px, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            // ligne du bas en premier : on retourne ; les couleurs sont déjà multipliées par leur transparence, comme Android les veut
            val row = px * 4; val a = ByteArray(row); val flipped = ByteBuffer.allocate(row * px)
            for (y in px - 1 downTo 0) { buf.position(y * row); buf.get(a); flipped.put(a) }
            flipped.position(0)
            val big = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); big.copyPixelsFromBuffer(flipped)
            return Bitmap.createScaledBitmap(big, SIDE, SIDE, true)
        } finally {
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(d, surf); EGL14.eglDestroyContext(d, ctx)
        }
    }
}
