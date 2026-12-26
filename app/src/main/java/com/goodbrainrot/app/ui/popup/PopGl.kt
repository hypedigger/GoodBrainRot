package com.goodbrainrot.app.ui.popup

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import android.view.MotionEvent
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Random
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le livre animé — le livre lui-même : pages qui se tournent, pièces qui se dressent, toucher, caméra, rendu.
// Tout l'état du livre vit sur le fil de rendu ; l'écran lit [page], [landed], [picked] et envoie ses demandes par [post].
// ===========================================================================

/** Vue 3D ; [over] : posée au-dessus d'un autre dessin. */
internal class PopView(ctx: Context, val book: PopBook) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(Msaa)
        preserveEGLContextOnPause = true
        setRenderer(book)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        // au-delà de 2,4 millions de points, l'œil ne voit plus la différence mais la batterie, si
        val k = sqrt(Quality.pixels(2_400_000f) / (w * h).coerceAtLeast(1)); if (k < 1f) holder.setFixedSize((w * k).toInt(), (h * k).toInt()) else holder.setSizeFromLayout()
        book.touchW = w.toFloat(); book.touchH = h.toFloat()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex; val a = e.actionMasked; val t = e.eventTime
        when (a) {
            MotionEvent.ACTION_DOWN -> { val x = e.x; val y = e.y; queueEvent { book.down(x, y, t) } }
            MotionEvent.ACTION_MOVE -> { val x = e.x; val y = e.y; queueEvent { book.move(x, y, t) } }
            MotionEvent.ACTION_UP -> { val x = e.x; val y = e.y; queueEvent { book.up(x, y, t) } }
            MotionEvent.ACTION_CANCEL -> queueEvent { book.up(-1f, -1f, t) }
            // un doigt de plus : seul le premier compte
            MotionEvent.ACTION_POINTER_UP -> if (i == 0) { val x = e.x; val y = e.y; queueEvent { book.up(x, y, t) } }
        }
        return true
    }
    private object Msaa : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
            for (samples in intArrayOf(4, 2, 0)) {
                val spec = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, 0x40,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                val n = IntArray(1); val out = arrayOfNulls<EGLConfig>(1)
                if (egl.eglChooseConfig(d, spec, out, 1, n) && n[0] > 0) return out[0]!!
            }
            val n = IntArray(1); val out = arrayOfNulls<EGLConfig>(1)
            egl.eglChooseConfig(d, intArrayOf(EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_NONE), out, 1, n)
            return out[0] ?: throw IllegalArgumentException("no EGL config")
        }
    }
}

/** Ce que le livre dit à l'écran (appelé depuis le fil de rendu). */
internal interface PopEvents {
    fun sound(id: Int, volume: Float, pitch: Float)
    /** Une double page vient d'être touchée quelque part (l'aide s'efface). */
    fun touched()
    fun picked(choice: Int)
}

/**
 * Un livre de [spreads] doubles pages. Position [page] : 0 fermé (couverture), 1..spreads, spreads + 1 fermé (dos).
 */
internal class PopBook(val spreads: Int, private val coverColor: Int, private val front: PageTex, private val backTex: PageTex, private val events: PopEvents, startAt: Int = 0) : GLSurfaceView.Renderer {
    // ------------------------------------------------------------------ ce que l'écran lit
    @Volatile var page = startAt; private set
    @Volatile var turning = false; private set
    @Volatile var failed = false; private set
    @Volatile var ready = false; private set
    /** Zone libre de l'écran pour le livre (pixels de la vue). */
    @Volatile var freeTop = 0f; @Volatile var freeBottom = 0f; @Volatile var freeLeft = 0f; @Volatile var freeRight = 0f
    @Volatile var touchW = 1f; @Volatile var touchH = 1f; @Volatile var density = 2f
    /** Histoire du soir : 0 = éveillé, 1 = tout dort. */
    @Volatile var dusk = 0f
    /** Voile noir par-dessus tout (0..1). */
    @Volatile var dark = 0f
    /** Le livre ne se touche plus. */
    @Volatile var locked = false
    /** Pages collées : on touche la scène, mais rien ne se tourne. */
    @Volatile var still = false
    /** Feuilles que l'on peut tourner (0 : la couverture, [spreads] : le dos). */
    @Volatile var leaves = 0..spreads
    /** Cadre : 1 = tout le livre, moins = de plus près. */
    @Volatile var frame = 1f
    @Volatile var pace = 1f

    private val shown = arrayOfNulls<Spread>(spreads + 2)
    private val todo = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()
    fun post(b: () -> Unit) { todo.add(b); FramePacer.wake() }

    /** Fournit (ou remplace, après un choix) la double page [i]. */
    fun put(i: Int, s: Spread?) = post { shown[i]?.let { if (it !== s) free(it) }; shown[i] = s }
    fun has(i: Int): Boolean = i == 0 || i == spreads + 1 || (i in shown.indices && shown[i]?.pages != null)
    /** Tourne une page toute seule. */
    fun turn(forward: Boolean) = post { startAuto(forward) }

    /** Revient d'un coup au livre fermé, première de couverture dessus. */
    fun rewind() = post { if (!turner.active) { shown[page]?.shut(); page = 0; camOpen = 0f } }

    // ------------------------------------------------------------------ état du livre
    private val levels = BookLevels(spreads + 1)
    private val turner = Turner()
    private var from = 0                       // feuille en l'air : entre les positions from et from + 1
    private val leaf = Sheet(); private val left = Sheet(); private val right = Sheet()
    private var time = 0f; private var last = 0L
    private var yaw = 0f; private var pitchUp = 0f; private var yawTo = 0f; private var pitchTo = 0f
    private var camC = 0.5f; private var camOpen = 0f; private var fitDist = 0f; private var shiftX = 0f; private var shiftY = 0f; private var fitKey = 0L
    private var calm = 0f

    private fun pos(): Float = if (turner.active) from + turner.t else page.toFloat()

    private fun canLeaf(i: Int) = !still && i in leaves && has(i) && has(i + 1)
    private fun startAuto(forward: Boolean) {
        if (turner.active) { if (!turner.held) turner.auto(if (forward) 1 else 0); return }
        val f = if (forward) page else page - 1; if (!canLeaf(f)) return
        from = f; leaf.stiff = f == 0 || f == spreads; turner.pace = pace; turner.auto(if (forward) 1 else 0); turning = true
        events.sound(Snd.PAPER, 1f, 1f)
    }

    private fun advance(dt: Float) {
        while (true) (todo.poll() ?: break).invoke()
        time += dt; calm += (dusk - calm) * min(1f, dt * 0.8f)
        if (turner.held) turner.pull(solve(fingerX + grabOff)); grabOff *= 1f - min(1f, dt * 2.2f)
        val land = turner.step(dt)
        if (land >= 0) {
            val was = page; page = from + land; turning = false
            if (page != was) shown[was]?.shut()
            events.sound(Snd.SOFT, 0.8f, 1f); puff()
        }
        val i = pos()
        // charnière et piles
        for (s in arrayOf(leaf, left, right)) { s.y0 = levels.spine(i); s.slopeR = levels.slopeR(i); s.slopeL = levels.slopeL(i) }
        leaf.t = turner.t; leaf.lead = turner.lead; leaf.twist = turner.twist
        left.t = 1f; right.t = 0f; left.lead = 0f; right.lead = 0f
        val ends = floatArrayOf(0f, 0f)
        if (turner.active) {
            ends[0] = PIF - leaf.angle(0.35f, 0f); ends[1] = leaf.angle(0.35f, 0f)
            scene(from, leaf, left, ends[0], dt); scene(from + 1, right, leaf, ends[1], dt)
        } else scene(page, right, left, PIF, dt)
        for (k in shown.indices) if (abs(k - i) >= 1.01f) shown[k]?.let { if (it.ctx.age != 0f) it.shut() }
        yaw += (yawTo - yaw) * min(1f, dt * 6f); pitchUp += (pitchTo - pitchUp) * min(1f, dt * 6f)
        if (grip != GRIP_ORBIT) { yawTo *= 1f - min(1f, dt * 1.6f); pitchTo *= 1f - min(1f, dt * 1.6f) }
        parts(dt)
    }

    private fun scene(k: Int, r: Sheet, l: Sheet, open: Float, dt: Float) {
        val s = shown.getOrNull(k) ?: return
        val c = s.ctx; c.time = time; c.open = open / PIF; c.calm = calm
        c.age = if (c.open > 0.90f) c.age + dt else if (c.open < 0.70f) 0f else c.age
        s.update(dt)
        var h = dt; while (h > 0f) { val q = min(h, 1f / 90f); for (st in s.stands) Folding.place(st, r, l, open, q, calm); h -= q }
        for (st in s.stands) st.root.update(IDENT, c)
        if (s.ambient != Fx.NONE && c.open > 0.97f && calm < 0.95f && rnd.nextFloat() < dt * 5f * (1f - calm * 0.7f)) ambient(s.ambient)
    }

    // ------------------------------------------------------------------ caméra
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val inv = FloatArray(16)
    private var ex = 0f; private var ey = 0f; private var ez = 0f
    private val tmp = FloatArray(3)

    private fun camera(dt: Float) {
        val i = pos(); val shutF = clamp01(1f - i); val shutB = clamp01(i - spreads)
        val x0 = lerp(-1.05f, 0f, smooth(0f, 1f, shutF)) * frame; val x1 = lerp(1.05f, 0f, smooth(0f, 1f, shutB)) * frame
        val shut = max(shutF, shutB); val top = lerp(0.98f, 0.12f, smooth(0f, 1f, shut))
        val w = touchW; val h = touchH; val tall = clamp01((h / w - 0.7f) / 0.9f)
        val pitch = (lerp(33f, 45f, tall) + shut * 14f + pitchUp + sin(time * 0.31f) * 0.5f).coerceIn(14f, 74f) * PIF / 180f; val yw = (yaw + sin(time * 0.23f) * 0.9f * (1f - calm)) * PIF / 180f
        val cx = (x0 + x1) / 2f; val cy = top * 0.36f; val cz = 0.02f; val fov = 27f
        val fx = freeLeft; val rx = if (freeRight > 0f) freeRight else w; val ty = freeTop; val by = if (freeBottom > 0f) freeBottom else h
        val ndcW = (rx - fx) / w * 2f; val ndcH = (by - ty) / h * 2f
        fun aim(d: Float) { ex = cx + sin(yw) * cos(pitch) * d; ey = cy + sin(pitch) * d; ez = cz + cos(yw) * cos(pitch) * d
            M4.perspective(proj, fov, w / h, 0.1f, 30f); M4.lookAt(view, ex, ey, ez, cx, cy, cz); M4.mul(vp, proj, view) }
        // la distance qui fait tenir le livre et son décor dans la place libre (sans tenir compte du balancement de la caméra)
        val key = ((x0 * 500).toLong() shl 40) xor ((x1 * 500).toLong() shl 28) xor (w.toLong() shl 14) xor h.toLong() xor (((ty + by * 3) * 7 + rx * 5 + fx).toLong() shl 3) xor ((pitchUp + yaw * 3f) * 4).toLong() xor ((frame * 100).toLong() shl 50)
        if (key != fitKey) {
            fitKey = key; var a = 1.5f; var b = 16f
            val zf = (PAGE_Z + 0.05f) * lerp(0.75f, 1f, clamp01(frame * 2f - 1f)); val pts = floatArrayOf(x0, 0f, zf, x1, 0f, zf, x0, 0f, -PAGE_Z * frame - 0.03f, x1, 0f, -PAGE_Z * frame - 0.03f, x0 * 0.62f + cx * 0.38f, top, -0.32f, x1 * 0.62f + cx * 0.38f, top, -0.32f, x0 * 0.9f, top * 0.5f, 0f, x1 * 0.9f, top * 0.5f, 0f, x0, 0.15f * shut, -PAGE_Z * frame - 0.04f, x1, 0.15f * shut, -PAGE_Z * frame - 0.04f)
            var mx = 0f; var my = 0f
            repeat(18) { val d = (a + b) / 2f; aim(d); var l = 9f; var r = -9f; var lo = 9f; var hi = -9f
                for (k in 0 until pts.size / 3) { project(pts[k * 3], pts[k * 3 + 1], pts[k * 3 + 2]); l = min(l, tmp[0]); r = max(r, tmp[0]); lo = min(lo, tmp[1]); hi = max(hi, tmp[1]) }
                mx = (l + r) / 2f; my = (lo + hi) / 2f
                if (r - l > ndcW * 0.965f || hi - lo > ndcH * 0.96f) a = d else b = d }
            fitDist = b
            shiftX = ((fx + rx) / w - 1f) - mx; shiftY = (1f - (ty + by) / h) - my
        }
        val k = if (camOpen == 0f) 1f else min(1f, dt * 7f); camOpen = 1f
        dist += (fitDist - dist) * k; sx += (shiftX - sx) * k; sy += (shiftY - sy) * k
        aim(dist); proj[8] = -sx; proj[9] = -sy; M4.mul(vp, proj, view); M4.invert(inv, vp)
    }
    private var dist = 5f; private var sx = 0f; private var sy = 0f
    /** Projette en coordonnées -1..1 (dans [tmp]). */
    private fun project(x: Float, y: Float, z: Float) {
        val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
        tmp[0] = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w; tmp[1] = (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w; tmp[2] = w
    }
    private fun px() = (tmp[0] + 1f) / 2f * touchW
    private fun py() = (1f - tmp[1]) / 2f * touchH

    // ------------------------------------------------------------------ toucher
    private var grip = GRIP_NONE
    private var startX = 0f; private var startY = 0f; private var fingerX = 0f; private var fingerY = 0f; private var fingerT = 0L; private var flick = 0f
    private var grabS = 0.9f; private var grabZ = 0f; private var grabOff = 0f
    private var hold: Handle? = null; private var holdP: Param? = null; private var holdStart = 0f; private var axisX = 0f; private var axisY = 0f; private var holdSpread: Spread? = null; private var tick = 0f
    private var orbitYaw = 0f; private var orbitPitch = 0f

    fun down(x: Float, y: Float, t: Long) {
        if (locked) return
        startX = x; startY = y; fingerX = x; fingerY = y; fingerT = t; flick = 0f; grip = GRIP_WAIT; hold = null
        events.touched()
        if (turner.active) { if (!turner.held) { grabAt(x, y); turner.grab(0, grabZ / PAGE_Z); grabOff = leafX(turner.t) - x; grip = GRIP_PAGE }; return }
        val s = shown.getOrNull(page) ?: return
        val hit = pick(s, x, y) ?: return
        val p = s.params[hit.param]; hold = hit; holdP = p; holdStart = p.v; holdSpread = s
        when (hit.pull) {
            Pull.POKE -> { p.vel += 11f * (1f - 0.6f * calm); act(hit) }
            Pull.FLAP -> { p.to = if (p.to > 0.5f) 0f else 1f; act(hit) }
            Pull.TAB -> { p.held = true; p.to = p.v; axis(hit); events.sound(hit.sound, 0.6f, 1f) }
            Pull.WHEEL -> { p.held = true; p.vel = 0f; centre(hit); tick = p.v }
        }
        if (hit.choice >= 0) { s.choice = hit.choice; events.picked(hit.choice) }
    }

    fun move(x: Float, y: Float, t: Long) {
        if (grip == GRIP_NONE) return
        val dt = (t - fingerT).coerceAtLeast(1L) / 1000f; val dx = x - fingerX; val dy = y - fingerY; val ox = fingerX; val oy = fingerY
        fingerX = x; fingerY = y; fingerT = t
        val h = hold; val p = holdP
        if (h != null && p != null && h.pull == Pull.TAB) {
            val l = axisX * axisX + axisY * axisY; if (l > 1f) p.to = clamp01(holdStart + ((x - startX) * axisX + (y - startY) * axisY) / l); return
        }
        if (h != null && p != null && h.pull == Pull.WHEEL) {
            val a0 = kotlin.math.atan2(oy - axisY, ox - axisX); val a1 = kotlin.math.atan2(y - axisY, x - axisX); var d = a1 - a0; if (d > PIF) d -= 2 * PIF; if (d < -PIF) d += 2 * PIF
            d /= 2f * PIF; p.v += d; p.vel = lerp(p.vel, (d / dt).coerceIn(-2.5f, 2.5f), 0.4f)
            if (abs(p.v - tick) > 0.125f) { tick = p.v; events.sound(h.sound, 0.35f, 1f) }
            return
        }
        when (grip) {
            GRIP_WAIT -> {
                val mx = x - startX; val my = y - startY; val far = 9f * density
                if (abs(mx) > far && abs(mx) > abs(my) * 0.8f && (hold == null || abs(mx) > far * 2f)) {
                    // le doigt a glissé de côté : c'est une page qu'on tourne
                    val f = if (mx < 0f) page else page - 1
                    if (canLeaf(f) && onBook(startX, startY)) {
                        from = f; leaf.stiff = f == 0 || f == spreads; turner.pace = pace; grabAt(startX, startY); turner.grab(if (mx < 0f) 0 else 1, grabZ / PAGE_Z); turning = true
                        grabOff = leafX(turner.t) - x; grip = GRIP_PAGE; hold = null; events.sound(Snd.PAPER, 0.8f, 1f)
                    } else { grip = GRIP_ORBIT; orbitYaw = yawTo; orbitPitch = pitchTo; startX = x; startY = y }
                } else if (abs(my) > far * 1.3f && hold == null) { grip = GRIP_ORBIT; orbitYaw = yawTo; orbitPitch = pitchTo; startX = x; startY = y }
            }
            GRIP_PAGE -> { val w = leafSpan(); flick = lerp(flick, -(dx / dt) / w, 0.35f) }
            GRIP_ORBIT -> { yawTo = (orbitYaw - (x - startX) / touchW * 60f).coerceIn(-26f, 26f); pitchTo = (orbitPitch + (y - startY) / touchH * 60f).coerceIn(-17f, 26f) }
        }
    }

    fun up(x: Float, y: Float, t: Long) {
        val g = grip; grip = GRIP_NONE
        val h = hold; val p = holdP; hold = null; holdP = null
        if (h != null && p != null) {
            p.held = false
            if (h.pull == Pull.TAB) {
                // un simple toucher sur la languette la tire (ou la repousse) d'elle-même
                if (abs(x - startX) + abs(y - startY) < 12f * density) { p.to = if (holdStart > 0.5f) 0f else 1f; slide = p } else { p.to = p.v }
            } else if (h.pull == Pull.WHEEL && abs(x - startX) + abs(y - startY) < 12f * density) p.vel = 0.9f
            return
        }
        if (g == GRIP_PAGE) { if (t - fingerT > 90) flick = 0f; turner.release(flick); return }
        if (g == GRIP_WAIT && x >= 0f && !turner.active) {
            // toucher le bord d'une page la tourne aussi
            ground(x, y); if (abs(tmp[2]) < PAGE_Z * 1.1f && abs(tmp[0]) in 0.72f..1.15f || page == 0 || page == spreads + 1) startAuto(if (page == 0) true else if (page == spreads + 1) false else tmp[0] > 0f)
        }
    }
    private var slide: Param? = null

    private fun act(h: Handle) {
        M4.point(h.node.world, h.hx, h.hy, h.hz, tmp); toWorld(h.stand, tmp)
        events.sound(h.sound, 1f - 0.6f * calm, 0.92f + rnd.nextFloat() * 0.16f)
        if (h.fx != Fx.NONE) burst(h.fx, tmp[0], tmp[1] + 0.06f, tmp[2] + 0.06f, if (calm > 0.5f) 4 else 11)
    }
    private fun toWorld(s: Stand, q: FloatArray) { val m = if (q[0] < 0f) s.fl else s.fr; M4.point(m, q[0], q[1], q[2], q) }
    /** Centre de la zone et son axe (ou son centre) à l'écran. */
    private fun screenOf(h: Handle, dx: Float, dy: Float, dz: Float) {
        // (le glissement se mesure dans le repère de la pièce, pas dans celui du morceau qui bouge)
        M4.point(h.node.world, h.hx, h.hy, h.hz, tmp); tmp[0] += dx; tmp[1] += dy; tmp[2] += dz; toWorld(h.stand, tmp); project(tmp[0], tmp[1], tmp[2])
    }
    private fun axis(h: Handle) { screenOf(h, 0f, 0f, 0f); val ax = px(); val ay = py(); screenOf(h, h.dx, h.dy, h.dz); axisX = px() - ax; axisY = py() - ay }
    private fun centre(h: Handle) { screenOf(h, 0f, 0f, 0f); axisX = px(); axisY = py() }

    /** La zone la plus proche de l'œil sous le doigt ; les petites zones sont élargies à la taille d'un doigt. */
    private fun pick(s: Spread, x: Float, y: Float): Handle? {
        var best: Handle? = null; var bestD = 1e9f; var near: Handle? = null; var nearD = 1e9f
        for (h in s.handles) {
            if (h.node.hidden || s.ctx.open < 0.98f) continue
            screenOf(h, 0f, 0f, 0f); val cx = px(); val cy = py(); val w = tmp[2]
            M4.point(h.node.world, h.hx + h.hw, h.hy, h.hz, tmp); toWorld(h.stand, tmp); project(tmp[0], tmp[1], tmp[2]); val ux = px() - cx; val uy = py() - cy
            M4.point(h.node.world, h.hx, h.hy + h.hh, h.hz, tmp); toWorld(h.stand, tmp); project(tmp[0], tmp[1], tmp[2]); val vx = px() - cx; val vy = py() - cy
            val det = ux * vy - uy * vx; val dx = x - cx; val dy = y - cy; val d = sqrt(dx * dx + dy * dy)
            if (abs(det) > 1f) { val a = (dx * vy - dy * vx) / det; val b = (ux * dy - uy * dx) / det; if (a * a + b * b <= 1f && w < bestD) { best = h; bestD = w } }
            if (d < 25f * density && d < nearD) { near = h; nearD = d }
        }
        return best ?: near
    }
    /** Point de la page (y = 0) sous le doigt, dans [tmp]. */
    private fun ground(x: Float, y: Float) {
        val nx = x / touchW * 2f - 1f; val ny = 1f - y / touchH * 2f
        fun un(z: Float, o: FloatArray) { val w = inv[3] * nx + inv[7] * ny + inv[11] * z + inv[15]; for (k in 0..2) o[k] = (inv[k] * nx + inv[4 + k] * ny + inv[8 + k] * z + inv[12 + k]) / w }
        val a = FloatArray(3); val b = FloatArray(3); un(-1f, a); un(1f, b)
        val dy = b[1] - a[1]; val k = if (abs(dy) > 1e-5f) (0.04f - a[1]) / dy else 1f
        tmp[0] = a[0] + (b[0] - a[0]) * k; tmp[1] = 0.04f; tmp[2] = a[2] + (b[2] - a[2]) * k
    }
    private fun onBook(x: Float, y: Float): Boolean { ground(x, y); return abs(tmp[0]) < 1.25f && tmp[2] < PAGE_Z + 0.2f && tmp[2] > -2.2f }
    private fun grabAt(x: Float, y: Float) { ground(x, y); grabS = abs(tmp[0]).coerceIn(0.62f, 1f); grabZ = tmp[2].coerceIn(-PAGE_Z, PAGE_Z) }
    private fun leafX(t: Float): Float { val o = leaf.t; leaf.t = t; leaf.point(grabS, grabZ, tmp); leaf.t = o; project(tmp[0], tmp[1], grabZ); return px() }
    private fun leafSpan() = (leafX(0f) - leafX(1f)).coerceAtLeast(touchW * 0.25f)
    /** Avancement qui amène le point tenu sous le doigt. */
    private fun solve(x: Float): Float { var a = 0f; var b = 1f; repeat(15) { val m = (a + b) / 2f; if (leafX(m) > x) a = m else b = m }; return (a + b) / 2f }

    // ------------------------------------------------------------------ étincelles, confettis
    private val rnd = Random(4)
    private val pn = 220; private val pf = FloatArray(pn * 12); private val pk = IntArray(pn); private var pi = 0   // x y z vx vy vz vie max taille r g b
    private fun emit(k: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, c: Int) {
        val o = pi * 12; pk[pi] = k; pi = (pi + 1) % pn
        pf[o] = x; pf[o + 1] = y; pf[o + 2] = z; pf[o + 3] = vx; pf[o + 4] = vy; pf[o + 5] = vz; pf[o + 6] = life; pf[o + 7] = life; pf[o + 8] = size
        pf[o + 9] = ((c shr 16) and 255) / 255f; pf[o + 10] = ((c shr 8) and 255) / 255f; pf[o + 11] = (c and 255) / 255f
    }
    private fun burst(fx: Int, x: Float, y: Float, z: Float, n: Int) {
        repeat(n) { val a = rnd.nextFloat() * 6.28f; val v = 0.25f + rnd.nextFloat() * 0.45f; val c = CONF[rnd.nextInt(CONF.size)]
            val vx = cos(a) * v; val vy = 0.35f + sin(a) * v * 0.8f; val vz = 0.15f + rnd.nextFloat() * 0.2f
            when (fx) {
                Fx.STARS -> emit(2, x, y, z, vx, vy, vz, 0.8f + rnd.nextFloat() * 0.4f, 0.022f, 0xFFD45A)
                Fx.CONFETTI -> emit(0, x, y, z, vx * 1.3f, vy * 1.6f, vz, 1.8f, 0.018f, c)
                Fx.DROPS -> emit(3, x, y, z, vx * 0.7f, vy * 1.5f, vz, 0.9f, 0.014f, 0x9FE0FF)
                Fx.HEARTS -> if (it % 2 == 0) emit(4, x, y + 0.05f, z, vx * 0.5f, 0.3f + v * 0.4f, vz, 1.1f, 0.028f, if (it % 4 == 0) 0xFF6F8E else 0xFFA0B4)
                Fx.LEAVES -> emit(5, x, y, z, vx, vy, vz, 1.6f, 0.026f, if (it % 2 == 0) 0x7CC35A else 0xF2B441)
                Fx.SNOW -> emit(6, x, y, z, vx, vy, vz, 1.5f, 0.018f, 0xFFFFFF)
            } }
    }
    private fun ambient(fx: Int) { val x = rnd.nextFloat() * 2f - 1f; val z = rnd.nextFloat() - 0.5f
        when (fx) {
            Fx.SNOW -> emit(6, x, 1.15f, z, 0.03f, -0.16f, 0f, 6.5f, 0.012f + rnd.nextFloat() * 0.01f, 0xFFFFFF)
            Fx.LEAVES -> emit(5, x, 1.1f, z, 0.08f, -0.15f, 0f, 6.5f, 0.02f, if (rnd.nextBoolean()) 0xF2B441 else 0x9CCB5A)
            Fx.STARS -> emit(1, x, 0.1f + rnd.nextFloat() * 0.8f, z, 0.03f * (rnd.nextFloat() - 0.5f), 0.04f, 0f, 3.5f, 0.035f, 0xFFE28A)
            Fx.DROPS -> emit(3, x, 1.2f, z, -0.1f, -1.1f, 0f, 1.1f, 0.010f, 0xB9DCF2)
        } }
    /** Petit souffle quand la page se pose. */
    private fun puff() { if (calm < 0.6f) repeat(9) { emit(1, rnd.nextFloat() * 1.6f - 0.8f, 0.05f, PAGE_Z * (rnd.nextFloat() * 1.6f - 0.8f), (rnd.nextFloat() - 0.5f) * 0.3f, 0.12f, 0.1f, 0.9f, 0.03f, 0xFFF2D0) } }
    private fun parts(dt: Float) {
        slide?.let { p -> p.v += (p.to - p.v) * min(1f, dt * 7f); if (abs(p.to - p.v) < 0.004f) { p.v = p.to; slide = null } }
        for (i in 0 until pn) { val o = i * 12; if (pf[o + 6] <= 0f) continue; pf[o + 6] -= dt
            val slow = pf[o + 7] > 3f; val g = when (pk[i]) { 3 -> 1.6f; 0 -> 0.9f; 1 -> 0f; 4 -> -0.05f; else -> 0.55f }
            if (!slow) { pf[o + 4] -= g * dt; val d = 1f - min(1f, dt * 1.4f); pf[o + 3] *= d; pf[o + 5] *= d; if (pk[i] == 0 || pk[i] == 5) pf[o + 4] = max(pf[o + 4], -0.35f) }
            else pf[o] += sin(time * 1.3f + i) * 0.05f * dt
            pf[o] += pf[o + 3] * dt; pf[o + 1] += pf[o + 4] * dt; pf[o + 2] += pf[o + 5] * dt
            if (pf[o + 1] < 0.03f && pk[i] != 1) { pf[o + 1] = 0.03f; pf[o + 3] = 0f; pf[o + 5] = 0f; pf[o + 6] = min(pf[o + 6], 0.4f) } }
    }

    // ------------------------------------------------------------------ OpenGL
    private var gl: PopShaders.All? = null; private var gen = 0
    private var shadowTex = 0; private var shadowFbo = 0; private val shadowN = 1536
    private val shVP = FloatArray(16); private val shP = FloatArray(16); private val shV = FloatArray(16)
    private val dynV = FloatArray(8 * 9000); private var dynN = 0; private val dynB: FloatBuffer = ByteBuffer.allocateDirect(dynV.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); private var dynVbo = 0; private var dynVao = 0
    private var quadVbo = 0; private var fxVbo = 0; private val fxV = FloatArray(pn * 6 * 10 + 60 * 60); private val fxB: FloatBuffer = ByteBuffer.allocateDirect(fxV.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var surfW = 1; private var surfH = 1
    private val mix = FloatArray(32)

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        gen++; last = 0L
        gl = try { PopShaders.build(10) } catch (t: Throwable) { Log.e("PopBook", "GL", t); null }
        if (gl == null) { failed = true; return }
        val t = IntArray(3)
        GLES30.glGenTextures(1, t, 0); shadowTex = t[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shadowN, shadowN, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        for ((k, v) in listOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE,
            GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, v)
        GLES30.glGenFramebuffers(1, t, 0); shadowFbo = t[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); GLES30.glReadBuffer(GLES30.GL_NONE)
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) { Log.e("PopBook", "shadow map"); failed = true }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glGenBuffers(3, t, 0); dynVbo = t[0]; quadVbo = t[1]; fxVbo = t[2]
        GLES30.glGenVertexArrays(1, t, 0); dynVao = t[0]
        val q = ByteBuffer.allocateDirect(72).order(ByteOrder.nativeOrder()).asFloatBuffer(); q.put(floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f)).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 72, q, GLES30.GL_STATIC_DRAW)
        ready = !failed
    }
    override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) { surfW = w; surfH = h }

    override fun onDrawFrame(g: GL10?) {
        val now = FramePacer.glTime(); val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
        val s = gl ?: run { GLES30.glClearColor(0.2f, 0.2f, 0.35f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        advance(dt); camera(dt); looks()
        // ---- ombres
        val kx = -0.52f; val ky = 0.98f; val kz = 0.62f; val kl = sqrt(kx * kx + ky * ky + kz * kz); val dx = kx / kl; val dy = ky / kl; val dz = kz / kl
        M4.ortho(shP, 1.42f, 1.30f, 0.5f, 6f); M4.lookAt(shV, dx * 3f, 0.25f + dy * 3f, dz * 3f, 0f, 0.25f, 0f); M4.mul(shVP, shP, shV)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo); GLES30.glViewport(0, 0, shadowN, shadowN)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.5f, 2f)
        s.depth.use(); mat(s.depth, "uVP", shVP); scenes(s.depth, false); mat(s.depth, "uM", IDENT); mat(s.depth, "uL", IDENT); mat(s.depth, "uR", IDENT); bookSolids(null)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // ---- image
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, surfW, surfH)
        GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        lights(s.paper, dx, dy, dz); scenes(s.paper, true)
        lights(s.page, dx, dy, dz); bookSolids(s.page)
        lights(s.table, dx, dy, dz); vec3(s.table, "uT1", 6); vec3(s.table, "uT2", 9); dynN = 0; plane(7f); flushDyn()
        GLES30.glDepthMask(false); GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        s.back.use(); vec3(s.back, "uTop", 0); vec3(s.back, "uLow", 3); GLES30.glUniform1f(s.back.u("uAspect"), touchW / touchH); GLES30.glUniform1f(s.back.u("uTime"), time * (1f - calm * 0.6f))
        GLES30.glUniform1f(s.back.u("uHorizon"), horizon()); GLES30.glUniform2f(s.back.u("uPan"), yaw * 0.02f, 0f); GLES30.glUniform3f(s.back.u("uBokeh"), lerp(1f, mix[18], 0.7f), lerp(0.95f, mix[19], 0.7f), lerp(0.85f, mix[20], 0.7f)); quad()
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        s.fx.use(); mat(s.fx, "uVP", vp); drawFx()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); s.veil.use(); GLES30.glUniform3f(s.veil.u("uVeil"), 0.02f, 0.015f, 0.07f); GLES30.glUniform1f(s.veil.u("uDim"), dark); GLES30.glUniform1f(s.veil.u("uVig"), 0.34f + mix[21] * 0.22f)
        GLES30.glUniform2f(s.veil.u("uCenter"), sx * 0.6f, sy * 0.6f); quad()
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }
    private fun horizon(): Float { project(0f, 0f, -3.1f); return tmp[1].coerceIn(-0.9f, 0.92f) }

    /** Ambiance du moment : celle de la page, ou un mélange pendant qu'on tourne ; livre fermé, celle de la première. */
    private fun looks() {
        val i = pos(); val a = i.toInt().coerceIn(1, spreads); val b = (a + 1).coerceAtMost(spreads); val f = if (i < 1f) 0f else clamp01(i - a)
        val la = (shown[a] ?: shown[b])?.look ?: Looks.DAY; val lb = shown[b]?.look ?: la
        flat(la, mix, 1f - f, true); flat(lb, mix, f, false)
        // le soir tombe : la lumière du dehors baisse, la lampe reste
        val d = 1f - 0.62f * calm; for (k in 0..17) mix[k] *= if (k < 12) lerp(1f, 0.5f, calm) else d
        mix[21] = max(mix[21], calm)
    }
    private fun flat(l: Look, o: FloatArray, w: Float, first: Boolean) {
        fun rgb(at: Int, c: Int, k: Float, lin: Boolean) { for (q in 0..2) { var v = ((c shr (16 - q * 8)) and 255) / 255f; if (lin) v *= v; o[at + q] = (if (first) 0f else o[at + q]) + v * k * w } }
        rgb(0, l.bgTop, 1f, false); rgb(3, l.bgLow, 1f, false); rgb(6, l.table, 1f, false); rgb(9, l.table2, 1f, false)
        rgb(12, l.key, l.keyK, true); rgb(15, l.sky, l.ambK, true); rgb(18, l.lampC, 1f, true); rgb(22, l.ground, l.ambK * 0.7f, true)
        fun one(at: Int, v: Float) { o[at] = (if (first) 0f else o[at]) + v * w }
        one(21, l.night); for (q in 0..3) one(25 + q, l.lamp[q])
    }
    private fun vec3(p: Prog, n: String, at: Int, k: Float = 1f) = GLES30.glUniform3f(p.u(n), mix[at] * k, mix[at + 1] * k, mix[at + 2] * k)
    private fun mat(p: Prog, n: String, m: FloatArray) = GLES30.glUniformMatrix4fv(p.u(n), 1, false, m, 0)
    private fun lights(p: Prog, dx: Float, dy: Float, dz: Float) {
        p.use(); mat(p, "uVP", vp); GLES30.glUniform3f(p.u("uEye"), ex, ey, ez); GLES30.glUniform3f(p.u("uKeyDir"), dx, dy, dz)
        vec3(p, "uKey", 12); vec3(p, "uSky", 15); vec3(p, "uGnd", 22)
        val flick = 1f + 0.05f * sin(time * 7f) + 0.04f * sin(time * 11.3f)
        GLES30.glUniform3f(p.u("uLampPos"), mix[25], mix[26], mix[27]); vec3(p, "uLamp", 18, mix[28] * flick); GLES30.glUniform3f(p.u("uFill"), mix[15] * 0.18f, mix[16] * 0.18f, mix[17] * 0.18f)
        GLES30.glUniform1f(p.u("uExpo"), lerp(0.52f, 0.95f, mix[21])); mat(p, "uShadowVP", shVP); GLES30.glUniform1f(p.u("uTexel"), 1f / shadowN)
        // (au loin, la courtepointe prend la couleur du bas du fond)
        GLES30.glUniform4f(p.u("uBgMix"), mix[3], mix[4], mix[5], 1f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex); GLES30.glUniform1i(p.u("uShadow"), 1); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }

    private fun scenes(p: Prog, color: Boolean) {
        fun one(s: Spread) {
            if (s.ctx.open < 0.035f) return
            for (st in s.stands) {
                mat(p, "uL", st.fl); mat(p, "uR", st.fr)
                if (color) { GLES30.glUniformMatrix3fv(p.u("uNL"), 1, false, st.nl, 0); GLES30.glUniformMatrix3fv(p.u("uNR"), 1, false, st.nr, 0); GLES30.glUniform1f(p.u("uFlash"), 0f) }
                node(p, st.root, color)
            }
        }
        if (turner.active) { shown[from]?.let(::one); shown[from + 1]?.let(::one) } else shown[page]?.let(::one)
        GLES30.glBindVertexArray(0)
    }
    private fun node(p: Prog, n: Node, color: Boolean) {
        if (n.hidden) return
        n.mesh?.let { m -> bind(m); mat(p, "uM", n.world); if (color) GLES30.glUniform1f(p.u("uGlow"), n.glow * lerp(0.35f, 2.1f, mix[21]) * lerp(1f, 0.7f, calm)); GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.ix.size, GLES30.GL_UNSIGNED_SHORT, 0) }
        for (i in n.kids.indices) node(p, n.kids[i], color)
    }
    private fun bind(m: Mesh) {
        if (m.gen != gen) {
            val a = IntArray(2); GLES30.glGenVertexArrays(1, a, 0); m.vao = a[0]; m.gen = gen; GLES30.glBindVertexArray(m.vao); GLES30.glGenBuffers(2, a, 0)
            val fb = ByteBuffer.allocateDirect(m.v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(m.v).position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, a[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.v.size * 4, fb, GLES30.GL_STATIC_DRAW)
            val sb = ByteBuffer.allocateDirect(m.ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(m.ix).position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, a[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ix.size * 2, sb, GLES30.GL_STATIC_DRAW)
            for ((q, n, o) in ATTR) { GLES30.glEnableVertexAttribArray(q); GLES30.glVertexAttribPointer(q, n, GLES30.GL_FLOAT, false, PV * 4, o * 4) }
            bufs.getOrPut(m) { IntArray(2) }.also { it[0] = a[0]; it[1] = a[1] }
        } else GLES30.glBindVertexArray(m.vao)
    }
    private val bufs = java.util.IdentityHashMap<Mesh, IntArray>()
    /** Rend la mémoire du GPU d'une page qu'on ne reverra plus. */
    private fun free(s: Spread) {
        fun go(n: Node) { n.mesh?.let { m -> if (m.gen == gen) { bufs.remove(m)?.let { GLES30.glDeleteBuffers(2, it, 0) }; GLES30.glDeleteVertexArrays(1, intArrayOf(m.vao), 0); m.gen = -1 } }; n.kids.forEach(::go) }
        s.stands.forEach { go(it.root) }; s.pages?.forEach { if (it.gen == gen) { GLES30.glDeleteTextures(1, intArrayOf(it.id), 0); it.gen = -1 } }
    }
    private fun tex(t: PageTex) {
        if (t.gen != gen) {
            val a = IntArray(1); GLES30.glGenTextures(1, a, 0); t.id = a[0]; t.gen = gen; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t.id)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, t.bmp, 0); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        } else GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t.id)
    }

    // ------------------------------------------------------------------ feuilles, piles, couvertures (sommets refaits à chaque image)
    private fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
        if ((dynN + 1) * 8 > dynV.size) return
        val o = dynN++ * 8; dynV[o] = x; dynV[o + 1] = y; dynV[o + 2] = z; dynV[o + 3] = nx; dynV[o + 4] = ny; dynV[o + 5] = nz; dynV[o + 6] = u; dynV[o + 7] = w
    }
    private fun flushDyn() {
        if (dynN == 0) return
        GLES30.glBindVertexArray(dynVao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dynVbo); dynB.position(0); dynB.put(dynV, 0, dynN * 8).position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, dynN * 32, dynB, GLES30.GL_STREAM_DRAW)
        for (q in 0..2) { GLES30.glEnableVertexAttribArray(q); GLES30.glVertexAttribPointer(q, if (q == 2) 2 else 3, GLES30.GL_FLOAT, false, 32, q * 12) }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, dynN); GLES30.glBindVertexArray(0); dynN = 0
    }
    private fun plane(r: Float) { v(-r, 0f, r, 0f, 1f, 0f, 0f, 0f); v(r, 0f, r, 0f, 1f, 0f, 1f, 0f); v(r, 0f, -r, 0f, 1f, 0f, 1f, 1f); v(-r, 0f, r, 0f, 1f, 0f, 0f, 0f); v(r, 0f, -r, 0f, 1f, 0f, 1f, 1f); v(-r, 0f, -r, 0f, 1f, 0f, 0f, 1f) }

    private val NS = 20; private val NZ = 6
    private val gx = FloatArray((NS + 1) * (NZ + 1)); private val gy = FloatArray(gx.size); private val ga = FloatArray(gx.size)
    /** Grille d'une feuille de longueur [len], de demi-hauteur [hz]. */
    private fun grid(s: Sheet, len: Float) {
        for (j in 0..NZ) { val z = lerp(-PAGE_Z, PAGE_Z, j / NZ.toFloat()); var x = 0f; var y = s.y0; val sub = 3
            for (i in 0..NS) { val k = j * (NS + 1) + i; val c = i / NS.toFloat() * len; gx[k] = x; gy[k] = y; ga[k] = s.angle(min(1f, c), z)
                for (q in 0 until sub) { val h = len / NS / sub; val a = s.angle(min(1f, c + (q + 0.5f) * h), z); x += cos(a) * h; y += sin(a) * h } } }
    }
    /** Face de la feuille décalée de [off] du côté [side] (1 : dessus quand elle est à droite) ; [flip] : image retournée. */
    private fun face(off: Float, side: Float, hz: Float, flip: Boolean) {
        fun p(i: Int, j: Int) { val k = j * (NS + 1) + i; val nx = -sin(ga[k]); val ny = cos(ga[k]); val u = i / NS.toFloat()
            v(gx[k] + nx * off, gy[k] + ny * off, lerp(-hz, hz, j / NZ.toFloat()), nx * side, ny * side, 0f, if (flip) 1f - u else u, j / NZ.toFloat()) }
        for (j in 0 until NZ) for (i in 0 until NS) { p(i, j); p(i + 1, j); p(i + 1, j + 1); p(i, j); p(i + 1, j + 1); p(i, j + 1) }
    }
    /** Tranche de la feuille entre deux décalages. */
    private fun rim(a: Float, b: Float, hz: Float) {
        fun e(k: Int, o: Float, z: Float, nx: Float, ny: Float, nz: Float, w: Float) = v(gx[k] - sin(ga[k]) * o, gy[k] + cos(ga[k]) * o, z, nx, ny, nz, 0f, w)
        for (j in 0 until NZ) { val k = j * (NS + 1) + NS; val l = k + NS + 1; val z0 = lerp(-hz, hz, j / NZ.toFloat()); val z1 = lerp(-hz, hz, (j + 1f) / NZ); val nx = cos(ga[k]); val ny = sin(ga[k])
            e(k, a, z0, nx, ny, 0f, 0.3f); e(k, b, z0, nx, ny, 0f, 0.3f); e(l, b, z1, nx, ny, 0f, 0.3f); e(k, a, z0, nx, ny, 0f, 0.3f); e(l, b, z1, nx, ny, 0f, 0.3f); e(l, a, z1, nx, ny, 0f, 0.3f) }
        for (q in 0..1) { val r = if (q == 0) 0 else NZ * (NS + 1); val z = if (q == 0) -hz else hz; val nz = if (q == 0) -1f else 1f
            for (i in 0 until NS) { e(r + i, a, z, 0f, 0f, nz, 0.3f); e(r + i + 1, a, z, 0f, 0f, nz, 0.3f); e(r + i + 1, b, z, 0f, 0f, nz, 0.3f); e(r + i, a, z, 0f, 0f, nz, 0.3f); e(r + i + 1, b, z, 0f, 0f, nz, 0.3f); e(r + i, b, z, 0f, 0f, nz, 0.3f) } }
    }
    /** Pile de pages sous la feuille en place : côtés, du dessus jusqu'à la couverture. */
    private fun stack(hz: Float) {
        val bot = COVER_T * 0.9f
        fun t(k: Int) = max(bot, gy[k])
        for (q in 0..1) { val r = if (q == 0) 0 else NZ * (NS + 1); val z = if (q == 0) -hz else hz; val nz = if (q == 0) -1f else 1f
            for (i in 0 until NS) { val a = r + i; val b = a + 1; v(gx[a], bot, z, 0f, 0f, nz, 0f, bot); v(gx[b], bot, z, 0f, 0f, nz, 0f, bot); v(gx[b], t(b), z, 0f, 0f, nz, 0f, t(b)); v(gx[a], bot, z, 0f, 0f, nz, 0f, bot); v(gx[b], t(b), z, 0f, 0f, nz, 0f, t(b)); v(gx[a], t(a), z, 0f, 0f, nz, 0f, t(a)) } }
        val k = NS; val x = gx[k]; val n = if (x > 0f) 1f else -1f; val y = t(k)
        v(x, bot, -hz, n, 0f, 0f, 0f, bot); v(x, bot, hz, n, 0f, 0f, 1f, bot); v(x, y, hz, n, 0f, 0f, 1f, y); v(x, bot, -hz, n, 0f, 0f, 0f, bot); v(x, y, hz, n, 0f, 0f, 1f, y); v(x, y, -hz, n, 0f, 0f, 0f, y)
    }
    private fun slab(x0: Float, x1: Float, y0: Float, y1: Float, hz: Float) {
        fun q(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float, nx: Float, ny: Float, nz: Float) {
            fun p(x: Float, y: Float, z: Float) = v(x, y, z, nx, ny, nz, x + y, z + y)
            p(ax, ay, az); p(bx, by, bz); p(cx, cy, cz); p(ax, ay, az); p(cx, cy, cz); p(dx, dy, dz) }
        q(x0, y1, hz, x1, y1, hz, x1, y1, -hz, x0, y1, -hz, 0f, 1f, 0f); q(x0, y0, hz, x1, y0, hz, x1, y1, hz, x0, y1, hz, 0f, 0f, 1f); q(x0, y0, -hz, x1, y0, -hz, x1, y1, -hz, x0, y1, -hz, 0f, 0f, -1f)
        q(x1, y0, hz, x1, y0, -hz, x1, y1, -hz, x1, y1, hz, 1f, 0f, 0f); q(x0, y0, hz, x0, y0, -hz, x0, y1, -hz, x0, y1, hz, -1f, 0f, 0f)
    }

    /** Le livre ; [p] nul : passe d'ombre. */
    private fun bookSolids(p: Prog?) {
        val i = pos(); val a = if (turner.active) from else page; val b = if (turner.active) from + 1 else page     // positions à gauche et à droite
        val over = 0.035f; val hz = PAGE_Z; val chz = PAGE_Z + over
        fun kind(k: Int, t: PageTex? = null, c: Int = coverColor) { if (p == null) return; GLES30.glUniform1i(p.u("uKind"), k); if (t != null) { tex(t); GLES30.glUniform1i(p.u("uTex"), 0) }
            GLES30.glUniform3f(p.u("uTint"), ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f) }
        // couvertures à plat, dos du livre
        kind(2)
        if (b <= spreads) slab(0.004f, 1f + over, 0.0005f, COVER_T, chz)
        if (a >= 1) slab(-1f - over, -0.004f, 0.0005f, COVER_T, chz)
        val lv = levels.right(0f) + 0.004f; val shutF = clamp01(1f - i); val shutB = clamp01(i - spreads); val q = max(shutF, shutB) * PIF / 2f; val dir = if (shutB > shutF) -1f else 1f
        // le dos se couche quand on ouvre
        run { val x0 = dir * lv * 0.35f * cos(q); val ux = -dir * cos(q); val uy = sin(q); val n = 7; val th = 0.012f
            for (k in 0 until n) { val s0 = k / n.toFloat(); val s1 = (k + 1f) / n; fun bulge(s: Float) = sin(s * PIF) * 0.018f
                fun pt(s: Float, z: Float, nz: Float) { val o = bulge(s) + th; val nx = -dir * uy; val ny = cos(q); v(x0 + ux * lv * s * lerp(0.7f, 1f, sin(q)) + nx * o, 0.001f + uy * lv * s + max(0f, ny) * 0.004f + ny * o * 0.2f, z, nx, ny, nz, s, z) }
                pt(s0, -chz, 0f); pt(s1, -chz, 0f); pt(s1, chz, 0f); pt(s0, -chz, 0f); pt(s1, chz, 0f); pt(s0, chz, 0f) } }
        flushDyn()
        // page et pile de gauche
        if (a >= 1) { shown[a.coerceAtMost(spreads)]?.pages?.let { t ->
            grid(left, 1f); if (a <= spreads) { face(0f, -1f, hz, true); kind(0, t[0]); flushDyn(); stack(hz); kind(1); flushDyn() } }
            if (a == spreads + 1) { grid(left, 1f); stack(hz); kind(1); flushDyn(); coverTop(left, false, ::kind) } }
        if (b <= spreads) { if (b >= 1) shown[b]?.pages?.let { t -> grid(right, 1f); face(0f, 1f, hz, false); kind(0, t[1]); flushDyn(); stack(hz); kind(1); flushDyn() }
            else { grid(right, 1f); stack(hz); kind(1); flushDyn(); coverTop(right, true, ::kind) } }
        // la feuille en l'air
        if (turner.active) {
            if (leaf.stiff) {
                val f = from == 0
                leaf.y0 += if (f) COVER_T * (1f - turner.t) else COVER_T * turner.t
                grid(leaf, 1f + over)
                val lo = if (f) -COVER_T else 0f; val hi = if (f) 0f else COVER_T
                // dehors : l'image ; dedans : la page collée, un peu plus petite
                face(if (f) hi else lo, if (f) 1f else -1f, chz, !f); kind(3, if (f) front else backTex); flushDyn()
                face(if (f) lo else hi, if (f) -1f else 1f, chz, false); rim(lo, hi, chz); kind(2); flushDyn()
                grid(leaf, 1f); val t = shown[if (f) 1 else spreads]?.pages
                if (t != null) { face(if (f) lo - 0.002f else hi + 0.002f, if (f) -1f else 1f, hz, f); kind(0, t[if (f) 0 else 1]); flushDyn() }
                leaf.y0 = levels.spine(i)
            } else {
                grid(leaf, 1f); val h = LEAF_T / 2f
                shown[from]?.pages?.let { face(h, 1f, hz, false); kind(0, it[1]); flushDyn() }
                shown[from + 1]?.pages?.let { face(-h, -1f, hz, true); kind(0, it[0]); flushDyn() }
                rim(-h, h, hz); kind(1); flushDyn()
            }
        }
    }
    /** Livre fermé : la couverture posée sur la pile. */
    private fun coverTop(s: Sheet, f: Boolean, kind: (Int, PageTex?, Int) -> Unit) {
        val st = s.stiff; s.stiff = true; val y = s.y0; s.y0 += COVER_T
        grid(s, 1.035f); val chz = PAGE_Z + 0.035f; val side = if (f) 1f else -1f
        face(0f, side, chz, !f); kind(3, if (f) front else backTex, coverColor); flushDyn(); rim(if (f) -COVER_T else 0f, if (f) 0f else COVER_T, chz); kind(2, null, coverColor); flushDyn()
        s.stiff = st; s.y0 = y
    }

    private fun quad() { GLES30.glBindVertexArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo); GLES30.glEnableVertexAttribArray(0); for (k in 1..3) GLES30.glDisableVertexAttribArray(k); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6) }

    private fun drawFx() {
        var n = 0; val rx = view[0]; val ry = view[4]; val rz = view[8]; val ux = view[1]; val uy = view[5]; val uz = view[9]
        fun put(k: Int, x: Float, y: Float, z: Float, s: Float, rot: Float, r: Float, g: Float, b: Float, a: Float) {
            if ((n + 6) * 10 > fxV.size) return
            val c = cos(rot) * s; val d = sin(rot) * s
            for (q in Q) { val qx = if ((q and 1) == 0) -1f else 1f; val qy = if ((q and 2) == 0) -1f else 1f; val px = qx * c - qy * d; val py = qx * d + qy * c; val o = n++ * 10
                fxV[o] = x + rx * px + ux * py; fxV[o + 1] = y + ry * px + uy * py; fxV[o + 2] = z + rz * px + uz * py; fxV[o + 3] = qx; fxV[o + 4] = qy; fxV[o + 5] = r; fxV[o + 6] = g; fxV[o + 7] = b; fxV[o + 8] = a; fxV[o + 9] = k.toFloat() }
        }
        // halo de la lampe
        val k = mix[28]; if (k > 0.05f && !turner.active) put(1, mix[25], mix[26], mix[27], 0.55f, 0f, mix[18] * 0.5f, mix[19] * 0.5f, mix[20] * 0.5f, min(1f, k * 0.45f) * (shown[page.coerceIn(1, spreads)]?.ctx?.open ?: 0f))
        for (i in 0 until pn) { val o = i * 12; val l = pf[o + 6]; if (l <= 0f) continue; val f = l / pf[o + 7]
            put(pk[i], pf[o], pf[o + 1], pf[o + 2], pf[o + 8] * (if (pf[o + 7] > 3f) 1f else 0.5f + 0.7f * f), if (pk[i] == 4) sin(time * 4f + i) * 0.3f else if (pk[i] == 3 || pk[i] == 1) 0f else time * (if (i % 2 == 0) 2f else -2.4f) + i, pf[o + 9], pf[o + 10], pf[o + 11], min(1f, min(f * 3f, (1f - f) * 8f + 0.1f))) }
        if (n == 0) return
        GLES30.glBindVertexArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo); fxB.position(0); fxB.put(fxV, 0, n * 10).position(0); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, n * 40, fxB, GLES30.GL_STREAM_DRAW)
        val sz = intArrayOf(3, 2, 4, 1); var off = 0; for (q in 0..3) { GLES30.glEnableVertexAttribArray(q); GLES30.glVertexAttribPointer(q, sz[q], GLES30.GL_FLOAT, false, 40, off * 4); off += sz[q] }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, n)
    }

    private companion object {
        const val GRIP_NONE = 0; const val GRIP_WAIT = 1; const val GRIP_PAGE = 2; const val GRIP_ORBIT = 3
        val IDENT = FloatArray(16).also { M4.identity(it) }
        val ATTR = listOf(Triple(0, 3, 0), Triple(1, 3, 3), Triple(2, 2, 6), Triple(3, 4, 8))
        val CONF = intArrayOf(0xFF6F8E, 0xFFC94A, 0x6CC6F0, 0x7FD27A, 0xB48CF0, 0xFF9A55)
        val Q = intArrayOf(0, 1, 3, 0, 3, 2)
    }
}

/** Photo d'une figure seule, fond transparent, dans le contexte OpenGL courant (voir PopSnap). */
internal object PopPhoto {
    fun shoot(page: Spread, s: PopSnap.Shot, size: Int): IntArray? {
        val gl = PopShaders.build(6) ?: return null
        val c = page.ctx; c.open = 1f; c.age = 9f; c.time = 0.6f; page.update(0f)
        val id = FloatArray(16).also { M4.identity(it) }; val root = page.stands[0].root; root.update(id, c)
        val pr = FloatArray(16); val vw = FloatArray(16); val vp = FloatArray(16)
        val a = s.turn * PIF / 180f; val d = s.half / kotlin.math.tan(11f * PIF / 180f); val ex = sin(a) * d; val ey = s.cy + s.half * 0.75f; val ez = cos(a) * d
        M4.perspective(pr, 22f, 1f, d * 0.2f, d * 3f); M4.lookAt(vw, ex, ey, ez, 0f, s.cy, 0f); M4.mul(vp, pr, vw)
        // pas d'ombre portée : une carte d'ombre d'un point, toujours éclairée
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0])
        val one = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()); one.asIntBuffer().put(-1)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, 1, 1, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, one)
        for ((k, v) in listOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_NEAREST, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_NEAREST, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, v)
        GLES30.glViewport(0, 0, size, size); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_CULL_FACE)
        val p = gl.paper; p.use(); fun m(n: String, x: FloatArray) = GLES30.glUniformMatrix4fv(p.u(n), 1, false, x, 0)
        fun rgb(n: String, col: Int, k: Float) { fun q(sh: Int): Float { val z = ((col shr sh) and 255) / 255f; return z * z * k }; GLES30.glUniform3f(p.u(n), q(16), q(8), q(0)) }
        m("uVP", vp); m("uL", id); m("uR", id); m("uShadowVP", id); val i3 = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f); GLES30.glUniformMatrix3fv(p.u("uNL"), 1, false, i3, 0); GLES30.glUniformMatrix3fv(p.u("uNR"), 1, false, i3, 0)
        GLES30.glUniform3f(p.u("uEye"), ex, ey, ez); val l = sqrt(0.52f * 0.52f + 0.8f * 0.8f + 0.9f * 0.9f); GLES30.glUniform3f(p.u("uKeyDir"), -0.52f / l, 0.8f / l, 0.9f / l)
        rgb("uKey", s.look.key, s.look.keyK * 0.92f); rgb("uSky", s.look.sky, s.look.ambK); rgb("uGnd", s.look.ground, s.look.ambK * 0.7f); rgb("uFill", s.look.sky, 0.14f); rgb("uLamp", s.look.lampC, 0f); GLES30.glUniform3f(p.u("uLampPos"), 0f, 1f, 1f)
        GLES30.glUniform1f(p.u("uExpo"), lerp(0.60f, 0.98f, s.look.night)); GLES30.glUniform1f(p.u("uTexel"), 0f); GLES30.glUniform1i(p.u("uShadow"), 1); GLES30.glUniform1f(p.u("uFlash"), 0f)
        fun draw(n: Node) {
            if (n.hidden) return
            n.mesh?.let { q ->
                val b = IntArray(2); GLES30.glGenBuffers(2, b, 0); val fb = ByteBuffer.allocateDirect(q.v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(q.v).position(0); val sb = ByteBuffer.allocateDirect(q.ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(q.ix).position(0)
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, q.v.size * 4, fb, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, b[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, q.ix.size * 2, sb, GLES30.GL_STATIC_DRAW)
                for ((k, sz, o) in listOf(Triple(0, 3, 0), Triple(1, 3, 3), Triple(2, 2, 6), Triple(3, 4, 8))) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, sz, GLES30.GL_FLOAT, false, PV * 4, o * 4) }
                m("uM", n.world); GLES30.glUniform1f(p.u("uGlow"), n.glow * lerp(0.35f, 1.6f, s.look.night)); GLES30.glDrawElements(GLES30.GL_TRIANGLES, q.ix.size, GLES30.GL_UNSIGNED_SHORT, 0); GLES30.glDeleteBuffers(2, b, 0)
            }
            n.kids.forEach(::draw)
        }
        draw(root)
        val out = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder()); GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT, 1); GLES30.glReadPixels(0, 0, size, size, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, out)
        val px = IntArray(size * size); out.asIntBuffer().get(px); return px
    }
}
