package com.goodbrainrot.app.ui.fx

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Des mondes qui se plient : l'écran qu'on quitte se replie en accordéon, comme une carte en papier, et découvre le suivant.
 *
 *  - l'écran suivant est là tout de suite, dessous, et répond au doigt dès sa première image : seule une PHOTO du précédent se plie ;
 *  - cette photo (demi-définition) est prise quand le doigt se pose, dans un menu : rien à attendre quand il se relève. Pas prête :
 *    pas de pliage, on passe simplement à l'écran suivant ;
 *  - rien du tout en économie d'énergie, ou si le téléphone demande moins d'animations.
 */
internal object PaperFold {
    class Fold(val image: Bitmap, val back: Boolean, val id: Int)
    var now by mutableStateOf<Fold?>(null)
        private set
    /** L'écran affiché se laisse photographier (menus seulement : jamais pendant un jeu). */
    @Volatile var open = false
    var calm = false
        private set
    /** Numéro du dernier changement d'écran : un décor qui arrive juste après se déploie (voir [DeepScenery]). */
    var turns = 0; private set
    private var turnAt = 0L
    fun justTurned() = !calm && SystemClock.uptimeMillis() - turnAt < 400L

    private val shots = arrayOfNulls<Bitmap>(2); private var slot = 0; private val parts = arrayOfNulls<Bitmap>(3)
    private var takenAt = 0L; private var askedAt = 0L; private var ready: Bitmap? = null; private var asked = 0
    private val worker by lazy { Handler(HandlerThread("paper-fold").apply { start() }.looper) }
    private val main = Handler(android.os.Looper.getMainLooper())
    private val below = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER) }

    fun onTouch(a: Activity, ev: MotionEvent) {
        if (ev.actionMasked != MotionEvent.ACTION_DOWN || !open || now != null) return
        val t = SystemClock.uptimeMillis()
        if (t - askedAt < 220L) return
        askedAt = t; calm = resting(a)
        if (calm) { ready = null; return }
        val root = a.window.decorView; val w = root.width / 2; val h = root.height / 2
        if (w < 8 || h < 8) return
        val k = slot; slot = 1 - slot
        val shot = shots[k]?.takeIf { it.width == w && it.height == h } ?: try { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { shots[k] = it } } catch (e: OutOfMemoryError) { return }
        ready = null; val ticket = ++asked
        val gl = ArrayList<SurfaceView>(2).also { surfaces(root, it) }
        try {
            PixelCopy.request(a.window, shot, { r -> if (r == PixelCopy.SUCCESS) add(shot, gl, 0, ticket) }, worker)
        } catch (_: Throwable) {}   // fenêtre pas encore prête : pas de pliage
    }
    /** Les vues 3D ont leur propre surface : l'île sous la fenêtre, la mascotte par-dessus. On les ajoute une à une. */
    private fun add(shot: Bitmap, gl: List<SurfaceView>, i: Int, ticket: Int) {
        if (i >= gl.size) { done(shot, ticket); return }
        val v = gl[i]; val w = v.width / 2; val h = v.height / 2
        try {
            val b = parts[i]?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parts[i] = it }
            val at = IntArray(2); v.getLocationInWindow(at)
            PixelCopy.request(v, b, { r ->
                if (r == PixelCopy.SUCCESS) Canvas(shot).drawBitmap(b, null, Rect(at[0] / 2, at[1] / 2, at[0] / 2 + w, at[1] / 2 + h), if (v is com.goodbrainrot.app.ui.mascot.MascotGlView) null else below)
                add(shot, gl, i + 1, ticket)
            }, worker)
        } catch (_: Throwable) {}
    }
    private fun done(b: Bitmap, ticket: Int) { main.post { if (ticket == asked) { ready = b; takenAt = SystemClock.uptimeMillis() } } }
    private fun surfaces(v: View, out: ArrayList<SurfaceView>) {
        if (v is SurfaceView) { if (v.isShown && v.width > 16 && v.height > 16 && out.size < parts.size) out.add(v) }
        else if (v is ViewGroup) for (i in 0 until v.childCount) surfaces(v.getChildAt(i), out)
    }

    /** On change d'écran, à l'instant ; [back] : on revient en arrière, le papier se replie dans l'autre sens. */
    fun turn(back: Boolean) {
        turns++; turnAt = SystemClock.uptimeMillis()
        val b = ready; ready = null
        now = if (b != null && !calm && turnAt - takenAt < 1500L) Fold(b, back, turns) else null
    }
    internal fun end(id: Int) { if (now?.id == id) now = null }

    /** Durée du pliage ; au ralenti pour l'examiner : adb shell setprop log.tag.PaperFold DEBUG */
    internal val FOLD_S = if (android.util.Log.isLoggable("PaperFold", android.util.Log.DEBUG)) 6f else 0.36f
}

/** La photo de l'écran quitté, qui se plie par-dessus le nouveau. Elle ne prend aucun toucher. */
@Composable
internal fun PaperFoldHost(modifier: Modifier) {
    val fold = PaperFold.now ?: return
    var p by remember(fold.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(fold.id) {
        var start = 0L
        while (p < 1f) withFrameNanos { t -> if (start == 0L) start = t; p = ((t - start) / 1e9f / PaperFold.FOLD_S).coerceIn(0f, 1f) }
        PaperFold.end(fold.id)
    }
    val art = remember(fold.id) { FoldArt(fold) }
    Spacer(modifier.drawBehind { art.draw(this, p) })
}

/** Accordéon : plis en travers du grand côté ; un pli sur deux vient vers nous (plus large, plus clair), l'autre s'éloigne. */
private class FoldArt(private val fold: PaperFold.Fold) {
    private val tall = fold.image.height >= fold.image.width
    private val n = if (tall) 6 else 7
    private val cols = if (tall) SIDE else n; private val rows = if (tall) n else SIDE
    private val v = FloatArray((cols + 1) * (rows + 1) * 2)
    private val edge = FloatArray((n + 1) * 2)       // position et élargissement de chaque pli
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val face = Path()

    fun draw(s: DrawScope, p: Float) = with(s) {
        val e = p * p * (3f - 2f * p) * 0.35f + (1f - (1f - p) * (1f - p)) * 0.65f      // part aussitôt, finit en douceur
        val a = e * PI.toFloat() / 2f; val c = cos(a); val sn = sin(a)
        val long = if (tall) size.height else size.width; val wide = if (tall) size.width else size.height
        // vers le haut (ou la gauche) quand on avance, vers le bas (ou la droite) quand on revient
        for (k in 0..n) { val q = k / n.toFloat() * long * c; edge[k * 2] = if (fold.back) long - long * c + q else q; edge[k * 2 + 1] = if (k % 2 == 1) 1f + 0.11f * sn else 1f - 0.05f * sn }
        var o = 0
        for (j in 0..rows) for (i in 0..cols) {
            val k = if (tall) j else i; val m = (if (tall) i else j) / SIDE.toFloat()
            val across = wide * (0.5f + (m - 0.5f) * edge[k * 2 + 1]); val along = edge[k * 2]
            v[o++] = if (tall) across else along; v[o++] = if (tall) along else across
        }
        // ombre du papier sur le nouvel écran
        val rim = if (fold.back) edge[0] else edge[n * 2]; val reach = 46f * density * sn
        if (reach > 1f) {
            val from = if (fold.back) rim - reach else rim
            val dark = listOf(Color(0x59201530), Color(0x00201530)).let { if (fold.back) it.reversed() else it }
            if (tall) drawRect(Brush.verticalGradient(dark, from, from + reach), Offset(0f, from), Size(size.width, reach))
            else drawRect(Brush.horizontalGradient(dark, from, from + reach), Offset(from, 0f), Size(reach, size.height))
        }
        drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(fold.image, cols, rows, v, 0, null, 0, paint) }
        for (k in 0 until n) {
            val a0 = edge[k * 2]; val a1 = edge[k * 2 + 2]; val h0 = wide * 0.5f * edge[k * 2 + 1]; val h1 = wide * 0.5f * edge[k * 2 + 3]; val m = wide / 2f
            face.reset()
            if (tall) { face.moveTo(m - h0, a0); face.lineTo(m + h0, a0); face.lineTo(m + h1, a1); face.lineTo(m - h1, a1) }
            else { face.moveTo(a0, m - h0); face.lineTo(a0, m + h0); face.lineTo(a1, m + h1); face.lineTo(a1, m - h1) }
            face.close()
            if (k % 2 == 0) drawPath(face, Color.White, alpha = 0.20f * sn) else drawPath(face, Color(0xFF2A1B3D), alpha = 0.42f * sn)
        }
    }
    private companion object { const val SIDE = 6 }
}
