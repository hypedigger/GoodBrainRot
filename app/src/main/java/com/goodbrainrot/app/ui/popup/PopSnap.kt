package com.goodbrainrot.app.ui.popup

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

// ===========================================================================
// Petites images des figures du livre (boutons de choix) : photographiées par le même moteur, hors écran, une fois.
// ===========================================================================
internal object PopSnap {
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "story-pictures").apply { priority = Thread.MIN_PRIORITY + 1 } }.asCoroutineDispatcher()
    private val kept = ConcurrentHashMap<String, ImageBitmap>()

    /** Ce qu'on photographie : une pièce, le centre et la demi-hauteur du cadre. */
    class Shot(val cy: Float, val half: Float, val look: Look = Looks.DAY, val turn: Float = -10f, val px: Int = 288, val b: NodeMaker.() -> Unit)

    fun cached(key: String): ImageBitmap? = kept[key]
    suspend fun get(key: String, shot: () -> Shot): ImageBitmap? = kept[key] ?: withContext(thread) { kept[key] ?: try { take(shot())?.also { if (kept.size > 60) kept.clear(); kept[key] = it } } catch (t: Throwable) { Log.w("PopBook", "picture $key", t); null } }

    private fun take(s: Shot): ImageBitmap? {
        val size = s.px; val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); if (!EGL14.eglInitialize(d, v, 0, v, 1)) return null
        val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        for (samples in intArrayOf(4, 0)) { EGL14.eglChooseConfig(d, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 24, EGL14.EGL_RENDERABLE_TYPE, 0x40, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0); if (n[0] > 0) break }
        val c = cfg[0] ?: return null
        val ctx = EGL14.eglCreateContext(d, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        val surf = EGL14.eglCreatePbufferSurface(d, c, intArrayOf(EGL14.EGL_WIDTH, size, EGL14.EGL_HEIGHT, size, EGL14.EGL_NONE), 0)
        try {
            if (ctx == EGL14.EGL_NO_CONTEXT || surf == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(d, surf, surf, ctx)) return null
            val page = spread(s.look) { stand(0.5f, 0f) { s.b(this) } }
            val px = PopPhoto.shoot(page, s, size) ?: return null
            // (OpenGL compte les lignes depuis le bas)
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(java.nio.IntBuffer.wrap(IntArray(px.size) { px[(size - 1 - it / size) * size + it % size] }))
            return b.asImageBitmap()
        } finally {
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(d, surf); EGL14.eglDestroyContext(d, ctx)
        }
    }
}

/** Image d'une figure, nulle le temps qu'elle soit prête. */
@Composable internal fun rememberFigure(key: String, shot: () -> PopSnap.Shot): ImageBitmap? {
    var img by remember(key) { mutableStateOf(PopSnap.cached(key)) }
    LaunchedEffect(key) { if (img == null) img = PopSnap.get(key, shot) }
    return img
}
