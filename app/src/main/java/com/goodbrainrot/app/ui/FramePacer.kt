package com.goodbrainrot.app.ui

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import kotlin.math.abs
import kotlin.math.max

/**
 * Cadence d'image de TOUTE l'appli (batterie, chauffe) : un seul endroit décide quand une image est produite, pour
 * Compose (chaque `withFrameNanos`, chaque animation : [ComposeClock]) comme pour les vues OpenGL ([PacedGlView]).
 *
 *  - pleine cadence : 60 images/s au plus. L'écran est demandé à 60 Hz ; s'il reste plus rapide, on prend une
 *    synchro verticale sur deux (120 -> 60). Jamais de division qui saccade (90 Hz reste à 90, pas 45) ;
 *  - cadence calme : 30 images/s, quand personne ne touche l'écran depuis [MENU_IDLE_MS] dans un menu ou
 *    [PLAY_IDLE_MS] dans un jeu ; pleine cadence dès l'image qui suit un toucher ;
 *  - un moment qui se regarde sans toucher (course, film) garde la pleine cadence : [KeepFullFrameRate].
 *
 * Personne n'attend d'image : aucun réveil. Le temps transmis reste celui de la synchro verticale : la vitesse des
 * animations et des jeux ne dépend pas de la cadence.
 */
object FramePacer {
    private const val MENU_IDLE_MS = 3_000L
    private const val PLAY_IDLE_MS = 20_000L

    @Volatile private var periodNs = 16_666_667L
    @Volatile private var lastTouch = SystemClock.uptimeMillis()
    @Volatile private var fingerDown = false
    @Volatile private var idleMs = PLAY_IDLE_MS
    private val holds = AtomicInteger()

    /** Vrai quand l'appli tourne en cadence calme (30 images/s). */
    val calm: Boolean
        get() = !fingerDown && holds.get() == 0 && SystemClock.uptimeMillis() - lastTouch > idleMs

    // ------------------------------------------------------------------ branchement sur l'activité
    private var displayListener: DisplayManager.DisplayListener? = null
    private var owner = 0      // (identité de l'activité branchée : une ancienne qui se termine ne débranche pas la nouvelle)

    /** À la création de l'activité : demande un écran à 60 Hz et suit sa fréquence réelle. */
    @Suppress("DEPRECATION")
    fun attach(activity: Activity) {
        val display = activity.windowManager.defaultDisplay
        fun read() { display.refreshRate.let { if (it > 20f) periodNs = (1e9 / it).toLong() } }
        read()
        val mode = display.mode
        display.supportedModes
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight && it.refreshRate in 59f..61f }
            .minByOrNull { abs(it.refreshRate - 60f) }
            ?.let { m -> activity.window.attributes = activity.window.attributes.also { it.preferredRefreshRate = m.refreshRate } }
        val dm = activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayListener?.let { dm.unregisterDisplayListener(it) }
        displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) { if (id == display.displayId) read() }
        }.also { dm.registerDisplayListener(it, Handler(Looper.getMainLooper())) }
        owner = System.identityHashCode(activity)
        fingerDown = false
        wake()
    }

    fun detach(activity: Activity) {
        if (owner != System.identityHashCode(activity)) return
        displayListener?.let { (activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).unregisterDisplayListener(it) }
        displayListener = null
    }

    fun onTouch(ev: MotionEvent) {
        fingerDown = ev.actionMasked != MotionEvent.ACTION_UP && ev.actionMasked != MotionEvent.ACTION_CANCEL
        wake()
    }

    /** Écran affiché : un menu se calme vite, un jeu après une vraie absence. */
    fun onScreen(menu: Boolean) { idleMs = if (menu) MENU_IDLE_MS else PLAY_IDLE_MS; wake() }

    /** Repart en pleine cadence, sans attendre la fin de l'image calme en cours. */
    fun wake() {
        val slept = calm
        lastTouch = SystemClock.uptimeMillis()
        if (slept) { ComposeClock.hurry(); GlDriver.hurry() }
    }

    internal fun hold() { holds.incrementAndGet(); ComposeClock.hurry(); GlDriver.hurry() }
    internal fun release() { holds.decrementAndGet(); lastTouch = SystemClock.uptimeMillis() }

    // ------------------------------------------------------------------ temps de jeu (menu pause)
    @Volatile private var heldAt = 0L        // 0 = le temps passe
    @Volatile private var lost = 0L          // temps passé en pause depuis le lancement

    /**
     * Menu pause ([GamePause]) : le temps donné aux animations et aux jeux s'arrête, puis repart d'où il était. L'interface
     * répond toujours (elle reçoit des images à l'heure figée) ; les vues 3D gardent leur dernière image.
     */
    @Synchronized
    internal fun holdTime(on: Boolean) {
        val n = System.nanoTime()
        if (on) { if (heldAt == 0L) heldAt = n }
        else if (heldAt != 0L) { lost += n - heldAt; heldAt = 0L; wake() }
    }

    /** Heure [t] (System.nanoTime) moins le temps passé en pause : pour tout ce qui se dessine avec sa propre horloge. */
    @Synchronized
    fun playTime(t: Long = System.nanoTime()): Long { val h = heldAt; return (if (h != 0L && t > h) h else t) - lost }

    // ------------------------------------------------------------------ quelle synchro verticale donne une image
    /** Nombre de synchros verticales par image. */
    private fun step(): Int = max(1, (1e9 / periodNs / (if (calm) 30.0 else 60.0) + 0.1).toInt())

    @Volatile private var granted = 0L

    /**
     * Heure (System.nanoTime) de l'image en cours pour un rendu 3D : celle de la synchro verticale, donc des pas de temps
     * réguliers même quand le fil de rendu se réveille un peu tard. Sans synchro récente : l'heure tout court.
     */
    fun glTime(): Long { val g = granted; val n = System.nanoTime(); return playTime(if (n - g in 0L..60_000_000L) g else n) }

    /**
     * La synchro [t] donne-t-elle une image ? Décision commune à l'interface et à la 3D : elles avancent ensemble (les
     * étiquettes de l'île restent collées à leur lieu). Une synchro manquée ne coûte qu'elle : on repart de la suivante.
     */
    @Synchronized
    private fun due(t: Long): Boolean {
        val d = t - granted
        if (d <= periodNs / 2) return true                       // même synchro que l'autre horloge (ou image en retard)
        if (d < (step() - 0.5) * periodNs) return false
        granted = t
        return true
    }

    /** Délai avant de redemander une synchro : en cadence calme, on dort pendant celles qu'on sautera. */
    @Synchronized
    private fun nap(): Long {
        val s = step()
        if (s < 2 || !calm) return 0L
        return ((granted + (s - 1) * periodNs + 1_000_000L - System.nanoTime()) / 1_000_000L).coerceIn(0L, 40L)
    }

    // ------------------------------------------------------------------ Compose
    /** Horloge d'image de Compose (voir MainActivity) : toutes les animations de l'interface passent par elle. */
    object ComposeClock : MonotonicFrameClock, Choreographer.FrameCallback {
        private class Awaiter<R>(val onFrame: (Long) -> R, val co: CancellableContinuation<R>) {
            fun run(t: Long) { co.resumeWith(runCatching { onFrame(t) }) }
        }
        private val lock = Any()
        private var waiting = ArrayList<Awaiter<*>>()
        private var running = ArrayList<Awaiter<*>>()
        private var posted = false
        private var last = 0L
        private val choreographer: Choreographer by lazy(LazyThreadSafetyMode.NONE) { Choreographer.getInstance() }   // (fil principal)

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = suspendCancellableCoroutine { co ->
            val a = Awaiter(onFrame, co)
            synchronized(lock) {
                waiting.add(a)
                if (!posted) { posted = true; choreographer.postFrameCallbackDelayed(this, nap()) }
            }
            co.invokeOnCancellation { synchronized(lock) { waiting.remove(a) } }
        }

        override fun doFrame(t: Long) {
            synchronized(lock) {
                if (waiting.isEmpty()) { posted = false; return }
                if (!due(t)) { choreographer.postFrameCallback(this); return }
                posted = false
                val w = waiting; waiting = running; running = w
            }
            // (au sortir d'une pause, la synchro peut dater d'un peu avant la reprise : jamais de retour en arrière)
            last = max(last, playTime(t))
            for (i in running.indices) running[i].run(last)
            running.clear()
        }

        internal fun hurry() = synchronized(lock) {
            if (posted) { choreographer.removeFrameCallback(this); choreographer.postFrameCallback(this) }
        }
    }

    // ------------------------------------------------------------------ OpenGL
    /**
     * Demande les images des vues 3D depuis son propre fil : un à-coup de l'interface ne fait pas trembler un jeu.
     */
    internal object GlDriver : Choreographer.FrameCallback {
        private val views = CopyOnWriteArrayList<PacedGlView>()
        private val handler by lazy {
            Handler(HandlerThread("frame-pacer", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper)
        }
        private var choreographer: Choreographer? = null        // (fil du pilote)
        private var posted = false
        private val kick = Runnable {
            val c = choreographer ?: Choreographer.getInstance().also { choreographer = it }
            if (posted) c.removeFrameCallback(this)
            posted = views.isNotEmpty()
            if (posted) c.postFrameCallback(this)
        }

        fun add(v: PacedGlView) { if (views.addIfAbsent(v)) handler.post(kick) }
        fun remove(v: PacedGlView) { views.remove(v) }
        fun hurry() { if (views.isNotEmpty()) handler.post(kick) }

        override fun doFrame(t: Long) {
            posted = views.isNotEmpty()
            if (!posted) return
            if (due(t) && heldAt == 0L) for (v in views) v.requestRender()
            choreographer?.postFrameCallbackDelayed(this, nap())
        }
    }
}

/**
 * Vue OpenGL animée au rythme de [FramePacer]. `renderMode = RENDERMODE_CONTINUOUSLY` s'écrit comme d'habitude, mais les
 * images sont demandées une à une : jamais plus que la cadence, et aucune quand la vue est en pause, détachée ou cachée.
 */
internal open class PacedGlView(ctx: Context) : GLSurfaceView(ctx) {
    private var animated = false
    private var paused = false
    private var attached = false
    private var shown = false

    init { open.add(this) }

    private fun sync() { if (animated && attached && shown && !paused) FramePacer.GlDriver.add(this) else FramePacer.GlDriver.remove(this) }

    override fun setRenderMode(mode: Int) {
        animated = mode == RENDERMODE_CONTINUOUSLY
        super.setRenderMode(RENDERMODE_WHEN_DIRTY)
        sync()
    }
    override fun onPause() { paused = true; sync(); super.onPause() }
    override fun onResume() { super.onResume(); paused = false; sync() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); attached = true; open.add(this); sync() }
    override fun onDetachedFromWindow() { attached = false; open.remove(this); sync(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); shown = visibility == VISIBLE; sync() }

    // ---- la fin du contexte 3D est confiée à [GlSweep] : l'écran suivant s'ouvre sans attendre
    private var version = 2
    override fun setEGLContextClientVersion(version: Int) { this.version = version; super.setEGLContextClientVersion(version) }

    /** Autre fil qui se sert des objets de ce contexte (contexte partagé) : rien n'est effacé avant sa fin. */
    protected open fun helper(): Thread? = null

    companion object {
        /** Vues 3D en service, de leur création à leur départ de l'écran (fil principal). */
        private val open: MutableSet<PacedGlView> = Collections.newSetFromMap(WeakHashMap())
        fun isOpen(kind: Class<out PacedGlView>) = open.any { kind.isInstance(it) }
    }

    init {
        setEGLContextFactory(object : EGLContextFactory {
            private var config: EGLConfig? = null
            override fun createContext(egl: EGL10, display: EGLDisplay, config: EGLConfig): EGLContext {
                this.config = config
                return egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, version, EGL10.EGL_NONE))
            }
            override fun destroyContext(egl: EGL10, display: EGLDisplay, context: EGLContext) = GlSweep.end(egl, display, context, config, version, helper())
        })
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        super.surfaceCreated(holder)
        // (l'écran sait que 60 images/s suffisent, même s'il n'a pas suivi la demande de la fenêtre)
        if (Build.VERSION.SDK_INT >= 30) try { holder.surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) } catch (_: Exception) {}
    }
}

/**
 * Fin d'un contexte 3D, sur un fil à part : tout ce que le jeu a mis sur la carte graphique est effacé, puis le contexte est
 * détruit. Certains pilotes ne rendent pas d'eux-mêmes ce qu'on n'a pas effacé (sur l'émulateur, chaque ouverture d'un jeu
 * gardait ses maillages jusqu'à la fin de l'appli).
 */
private object GlSweep {
    private const val LEAST = 4_096; private const val MOST = 16_384
    private const val FEW = 512      // (chaque numéro de VAO inconnu coûte une ligne de journal à certains pilotes)
    private const val HELPER_MS = 10_000L
    private val worker by lazy { Executors.newSingleThreadExecutor { r -> Thread(r, "gl-sweep").apply { isDaemon = true } } }

    /** Depuis le fil de rendu, qui a déjà lâché le contexte et sa surface. */
    fun end(egl: EGL10, display: EGLDisplay, context: EGLContext, config: EGLConfig?, version: Int, helper: Thread?) {
        // (la GLSurfaceView referme l'affichage juste après : cette ouverture-ci le garde jusqu'à la fin du ménage)
        val held = egl.eglInitialize(display, IntArray(2))
        worker.execute {
            try {
                helper?.join(HELPER_MS)
                if (helper?.isAlive != true) free(egl, display, context, config, version)
            } catch (t: Throwable) { Log.w("GlSweep", "free", t) }
            if (!egl.eglDestroyContext(display, context)) Log.w("GlSweep", "context not destroyed: ${egl.eglGetError()}")
            if (held) egl.eglTerminate(display)
        }
    }

    /** Le contexte reprend la main sans surface ou, si le pilote en veut une, sur une surface d'un point. */
    private fun free(egl: EGL10, display: EGLDisplay, context: EGLContext, config: EGLConfig?, version: Int) {
        val none = EGL10.EGL_NO_SURFACE; var dot: EGLSurface? = null
        try {
            if (!egl.eglMakeCurrent(display, none, none, context)) {
                dot = egl.eglCreatePbufferSurface(display, config, intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE))
                if (dot == null || dot == none || !egl.eglMakeCurrent(display, dot, dot, context)) return
            }
            sweep(version)
        } finally {
            egl.eglMakeCurrent(display, none, none, EGL10.EGL_NO_CONTEXT)
            if (dot != null && dot != none) egl.eglDestroySurface(display, dot)
        }
    }

    /**
     * Efface tous les objets du contexte courant. Les pilotes donnent les numéros à la suite : un objet neuf dit jusqu'où
     * aller ; [LEAST] au moins, car certains redonnent d'abord les numéros rendus. Un numéro qui n'existe pas (ou plus) est
     * ignoré : un jeu peut avoir déjà effacé les siens.
     */
    private fun sweep(version: Int) {
        GLES20.glUseProgram(0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        names(LEAST, { GLES20.glGenFramebuffers(1, it, 0) }) { n, a -> GLES20.glDeleteFramebuffers(n, a, 0) }
        names(LEAST, { GLES20.glGenRenderbuffers(1, it, 0) }) { n, a -> GLES20.glDeleteRenderbuffers(n, a, 0) }
        names(LEAST, { GLES20.glGenTextures(1, it, 0) }) { n, a -> GLES20.glDeleteTextures(n, a, 0) }
        if (version >= 3) { GLES30.glBindVertexArray(0); names(FEW, { GLES30.glGenVertexArrays(1, it, 0) }) { n, a -> GLES30.glDeleteVertexArrays(n, a, 0) } }
        names(LEAST, { GLES20.glGenBuffers(1, it, 0) }) { n, a -> GLES20.glDeleteBuffers(n, a, 0) }
        // (programmes et shaders se partagent les mêmes numéros)
        for (i in 1..GLES20.glCreateProgram().coerceIn(256, 2_048)) if (GLES20.glIsProgram(i)) GLES20.glDeleteProgram(i) else if (GLES20.glIsShader(i)) GLES20.glDeleteShader(i)
    }
    private inline fun names(least: Int, gen: (IntArray) -> Unit, delete: (Int, IntArray) -> Unit) {
        val top = IntArray(1); gen(top)
        val n = top[0].coerceIn(least, MOST); delete(n, IntArray(n) { it + 1 })
    }
}

/**
 * Ce qu'un jeu 3D prépare sur la carte graphique (programmes, textures, maillages), un petit pas par image. Tout d'un bloc,
 * l'appli se figeait si l'enfant repartait pendant ce temps : la mise en pause d'une GLSurfaceView attend toujours la fin de
 * l'image en cours. (Thread GL uniquement ; un pas qui échoue lève son exception dans [step].)
 */
internal class GlLoader(private val tag: String) {
    private val todo = ArrayDeque<() -> Unit>()
    private var beganNs = 0L; private var longestNs = 0L

    /** Contexte GL neuf : tout est à refaire. */
    fun clear() = todo.clear()
    fun add(step: () -> Unit) {
        if (todo.isEmpty()) { beganNs = System.nanoTime(); longestNs = 0L }
        todo.addLast(step)
    }
    /** Avance d'un pas, ou de plusieurs s'ils sont rapides (pas plus d'une demi-image) ; faux s'il n'y avait rien à faire. */
    fun step(): Boolean {
        if (todo.isEmpty()) return false
        val t0 = System.nanoTime()
        do todo.removeFirst()() while (todo.isNotEmpty() && System.nanoTime() - t0 < 8_000_000L)
        val now = System.nanoTime(); longestNs = max(longestNs, now - t0)
        if (todo.isEmpty()) Log.i(tag, "loaded in ${(now - beganNs) / 1_000_000} ms, longest step ${longestNs / 1_000_000} ms")
        return true
    }
}

/** Tant que [active] : pleine cadence même sans toucher (course en cours, film, démonstration). */
@Composable
internal fun KeepFullFrameRate(active: Boolean = true) {
    if (active) DisposableEffect(Unit) { FramePacer.hold(); onDispose { FramePacer.release() } }
}
