package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import com.goodbrainrot.app.data.GuitarControls
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Scène de la guitare : géométrie de l'instrument, vie des cordes et des effets, et les quatre
// calques qui l'affichent.
//
// L'instrument est décrit dans son propre repère : u court le long du manche (tête → chevalet),
// v traverse les cordes (grave → aigu). En portrait u descend l'écran ; en paysage l'instrument
// est couché, tête à gauche, corde grave en bas. Le dessin et le toucher passent par ce repère.
//
// Calques : 1. décor + caisse (texture, dessinée une fois)  2. peinture animée et reflet qui passe
// 3. manche, tête, micros, chevalet (texture)  4. cordes au repos (texture, refaite seulement quand
// une corde se met à vibrer ou s'arrête)  5. cordes qui vibrent, lumières et effets (chaque image).
// Rien n'est alloué pendant qu'on joue : l'état vit dans des tableaux de taille fixe.
// ---------------------------------------------------------------------------------------------

internal const val GUITAR_MAX_STRINGS = 6
/** Doigts de l'enfant, puis ceux de l'air qui se joue tout seul (un par corde). */
internal const val GUITAR_TOUCHES = 10
internal const val GUITAR_MAX_FINGERS = GUITAR_TOUCHES + GUITAR_MAX_STRINGS
internal const val GUITAR_TRAIL = 14
internal const val GUITAR_PARTS = 140
internal const val GUITAR_RINGS = 20
internal const val GUITAR_TRAIL_S = 0.30f
internal const val GUITAR_BOLT_S = 0.24f
internal const val GUITAR_SHEEN_EVERY = 6.5f
internal const val GUITAR_SHEEN_S = 2.4f

/** Mesures de l'instrument pour une taille d'écran, un nombre de cordes et de frettes. */
internal class GuitarGeom {
    var cw = 0f; private set
    var ch = 0f; private set
    var dp = 1f; private set
    var land = false; private set
    var w = 1f; private set          // travers
    var l = 1f; private set          // longueur
    var n = 6; private set
    var frets = 12; private set
    var cx = 0f; private set
    var headLen = 0f; private set
    var headEnd = 0f; private set     // bout de la tête (u), juste avant le bord de l'écran
    var uNut = 0f; private set
    var uJoint = 1f; private set     // dernière frette : fin de la zone de jeu du manche
    var uFbEnd = 1f; private set
    var uBridge = 2f; private set
    var uEnd = 2f; private set
    var bodyLen = 1f; private set      // zone de la caisse sous le manche (micros, chevalet)
    var shapeLen = 1f; private set     // unité du contour de la caisse (elle remonte le long du manche)
    var fretH = 1f; private set
    var wNut = 1f; private set
    var wJoint = 1f; private set
    var nutT = 0f; private set
    val sNut = FloatArray(GUITAR_MAX_STRINGS)
    val sBr = FloatArray(GUITAR_MAX_STRINGS)
    val postU = FloatArray(GUITAR_MAX_STRINGS)
    val postV = FloatArray(GUITAR_MAX_STRINGS)
    val thick = FloatArray(GUITAR_MAX_STRINGS)
    val wound = BooleanArray(GUITAR_MAX_STRINGS)
    val ampMax = FloatArray(GUITAR_MAX_STRINGS)
    /** Ombre portée (vers le bas-droite de l'écran) et côté éclairé, dans le repère de l'instrument. */
    var shU = 1f; private set
    var shV = 1f; private set
    var lv = -1f; private set
    /** « Vers le haut de l'écran », dans le repère de l'instrument. */
    var upU = -1f; private set
    var upV = 0f; private set
    val panel = GuitarPanelPlace()
    var stamp = 0; private set

    fun set(cw: Float, ch: Float, n: Int, frets: Int, dp: Float, look: GuitarLook, controls: GuitarControls): Boolean {
        if (cw == this.cw && ch == this.ch && n == this.n && frets == this.frets && dp == this.dp && look === lastLook) return false
        lastLook = look
        this.cw = cw; this.ch = ch; this.dp = dp
        this.n = n.coerceIn(1, GUITAR_MAX_STRINGS); this.frets = frets.coerceAtLeast(1)
        land = cw > ch
        w = if (land) ch else cw
        l = if (land) cw else ch
        cx = w / 2f
        if (land) { shU = 1f; shV = -1f; lv = 1f; upU = 0f; upV = 1f } else { shU = 1f; shV = 1f; lv = -1f; upU = -1f; upV = 0f }

        // la tête est entière à l'écran (bout arrondi à [headEnd] du bord) : assez longue pour ses trois rangées de mécaniques
        headLen = (l * 0.115f).coerceIn(76f * dp, 112f * dp)
        headEnd = 8f * dp
        var body = (l * 0.21f).coerceIn(104f * dp, 230f * dp)
        // beaucoup de frettes : la caisse cède de la place pour garder des cases jouables
        if ((l - headLen - body) / this.frets < 34f * dp) body = max(100f * dp, l - headLen - this.frets * 34f * dp)
        bodyLen = body
        shapeLen = max(body * 1.9f, l * 0.33f)
        uNut = headLen
        uJoint = l - body
        fretH = (uJoint - uNut) / this.frets
        uFbEnd = uJoint + body * 0.045f
        uBridge = uJoint + body * 0.80f
        uEnd = uBridge + body * 0.09f
        nutT = 7f * dp
        wNut = w * look.nutW
        wJoint = w * look.jointW

        val k = this.n
        val mNut = wNut * 0.09f
        val wBr = wJoint * 1.04f
        val mBr = wBr * 0.09f
        for (i in 0 until GUITAR_MAX_STRINGS) {
            val f = if (k > 1) i.toFloat() / (k - 1) else 0.5f
            sNut[i] = cx - wNut / 2f + mNut + (wNut - 2f * mNut) * f
            sBr[i] = cx - wBr / 2f + mBr + (wBr - 2f * mBr) * f
            thick[i] = (look.thickMax + (look.thickMin - look.thickMax) * f) * dp
            wound[i] = look.allWound || (!look.nylon && i < (k + 1) / 2)
        }
        val spacing = if (k > 1) (sNut[1] - sNut[0]) else wNut
        // mécaniques : deux rangées, la corde extérieure s'enroule le plus près du sillet
        val nl = (k + 1) / 2
        val hl = headLen - nutT - headEnd
        for (i in 0 until k) {
            val left = i < nl
            val kk = if (left) i else k - 1 - i
            postU[i] = uNut - nutT - hl * (0.22f + 0.25f * kk)
            val edge = if (left) sNut[0] else sNut[k - 1]
            postV[i] = edge + (if (left) -1f else 1f) * (5f + 4f * kk) * dp
        }
        for (i in 0 until k) ampMax[i] = min(spacing * 0.30f, (4.5f * dp + thick[i] * 1.1f))
        panel.set(this, controls)
        stamp++
        return true
    }

    private var lastLook: GuitarLook? = null

    fun neckHalf(u: Float): Float = (wNut + (wJoint - wNut) * ((u - uNut) / (uJoint - uNut))) / 2f

    fun stringV(i: Int, u: Float): Float =
        if (u >= uNut) sNut[i] + (sBr[i] - sNut[i]) * ((u - uNut) / (uBridge - uNut))
        else sNut[i] + (postV[i] - sNut[i]) * ((uNut - u) / (uNut - postU[i])).coerceIn(0f, 1f)

    fun fretU(row: Int): Float = uNut + row * fretH

    fun uOf(x: Float, y: Float): Float = if (land) x else y
    fun vOf(x: Float, y: Float): Float = if (land) w - y else x
    fun xOf(u: Float, v: Float): Float = if (land) u else v
    fun yOf(u: Float, v: Float): Float = if (land) w - v else u

    /** Corde la plus proche : tout l'écran joue, il n'y a pas de zone morte à côté du manche. */
    fun colAt(u: Float, v: Float): Int {
        if (n <= 1) return 0
        val uu = u.coerceIn(uNut, uBridge)
        val first = stringV(0, uu)
        val step = (stringV(n - 1, uu) - first) / (n - 1)
        return ((v - first) / step + 0.5f).toInt().coerceIn(0, n - 1)
    }

    /** Case sous le doigt : 0 … frets-1 sur le manche (la tête compte comme la première), [frets] = la caisse. */
    fun zoneAt(u: Float): Int =
        if (u >= uJoint) frets else ((u - uNut) / fretH).toInt().coerceIn(0, frets - 1)
}

/** Vie de la guitare : cordes qui vibrent, doigts, traînée du médiator, particules, ondes, éclairs. */
internal class GuitarFx {
    /** Lu par les calques animés : chaque changement les redessine (sans recomposer). */
    var tick by mutableIntStateOf(0)
    var time = 0f; private set
    var fxKind = GF_MOTES
    var ring = 1.4f
    private var seed = 0x51F15E3D

    // cordes
    val amp = FloatArray(GUITAR_MAX_STRINGS)
    val phase = FloatArray(GUITAR_MAX_STRINGS)
    val nodeU = FloatArray(GUITAR_MAX_STRINGS)
    val pluckU = FloatArray(GUITAR_MAX_STRINGS)
    val flash = FloatArray(GUITAR_MAX_STRINGS)
    var energy = 0f; private set
    /** Cordes en train de vibrer (un bit par corde) : le calque des cordes au repos ne se redessine que s'il change. */
    var vibMask by mutableIntStateOf(0)
        private set

    // doigts
    val fOn = BooleanArray(GUITAR_MAX_FINGERS)
    val fCol = IntArray(GUITAR_MAX_FINGERS)
    val fZone = IntArray(GUITAR_MAX_FINGERS)
    val fU = FloatArray(GUITAR_MAX_FINGERS)
    val fV = FloatArray(GUITAR_MAX_FINGERS)
    val fPop = FloatArray(GUITAR_MAX_FINGERS)
    val fAlpha = FloatArray(GUITAR_MAX_FINGERS)
    private val fVel = FloatArray(GUITAR_MAX_FINGERS)

    // traînée du médiator
    val trU = FloatArray(GUITAR_MAX_FINGERS * GUITAR_TRAIL)
    val trV = FloatArray(GUITAR_MAX_FINGERS * GUITAR_TRAIL)
    val trAge = FloatArray(GUITAR_MAX_FINGERS * GUITAR_TRAIL) { 9f }
    val trHead = IntArray(GUITAR_MAX_FINGERS)
    val trBreak = BooleanArray(GUITAR_MAX_FINGERS * GUITAR_TRAIL)

    // particules
    val pKind = IntArray(GUITAR_PARTS) { -1 }
    val pU = FloatArray(GUITAR_PARTS)
    val pV = FloatArray(GUITAR_PARTS)
    val pVu = FloatArray(GUITAR_PARTS)
    val pVv = FloatArray(GUITAR_PARTS)
    val pAge = FloatArray(GUITAR_PARTS)
    val pLife = FloatArray(GUITAR_PARTS)
    val pSize = FloatArray(GUITAR_PARTS)
    val pRot = FloatArray(GUITAR_PARTS)
    val pCol = IntArray(GUITAR_PARTS)
    val pSpinV = FloatArray(GUITAR_PARTS)

    // ondes
    val rOn = BooleanArray(GUITAR_RINGS)
    val rU = FloatArray(GUITAR_RINGS)
    val rV = FloatArray(GUITAR_RINGS)
    val rAge = FloatArray(GUITAR_RINGS)
    val rLife = FloatArray(GUITAR_RINGS)
    val rSize = FloatArray(GUITAR_RINGS)
    val rCol = IntArray(GUITAR_RINGS)
    val rThick = BooleanArray(GUITAR_RINGS)

    // éclairs (un par corde)
    val bAge = FloatArray(GUITAR_MAX_STRINGS) { 9f }

    private fun rnd(): Float {
        seed = seed * 1664525 + 1013904223
        return ((seed ushr 8) and 0xFFFF) / 65535f
    }

    fun reset() {
        amp.fill(0f); flash.fill(0f); fOn.fill(false); fAlpha.fill(0f); trAge.fill(9f)
        pKind.fill(-1); rOn.fill(false); bAge.fill(9f); energy = 0f; vibMask = 0
    }

    /** Pose (ou déplace) le doigt [slot]. */
    fun finger(slot: Int, col: Int, zone: Int, u: Float, v: Float, fresh: Boolean) {
        if (slot !in 0 until GUITAR_MAX_FINGERS) return
        val moved = !fOn[slot] || fCol[slot] != col || fZone[slot] != zone
        fOn[slot] = true; fCol[slot] = col; fZone[slot] = zone; fU[slot] = u; fV[slot] = v
        fAlpha[slot] = 1f
        if (moved) { fPop[slot] = 0.35f; fVel[slot] = 14f }
        // traînée : un point par événement, la rupture marque le début d'un nouveau geste
        val h = (trHead[slot] + 1) % GUITAR_TRAIL
        trHead[slot] = h
        val k = slot * GUITAR_TRAIL + h
        trU[k] = u; trV[k] = v; trAge[k] = 0f; trBreak[k] = fresh
    }

    fun lift(slot: Int) {
        if (slot in 0 until GUITAR_MAX_FINGERS) fOn[slot] = false
    }

    fun liftAll() { fOn.fill(false) }

    private var quiet = 0

    /** La corde [col] est pincée en ([u], [v]) ; elle vibre de [node] au chevalet. [light] : un air joué tout seul, bien moins d'étincelles. */
    fun pluck(g: GuitarGeom, col: Int, node: Float, u: Float, v: Float, light: Boolean = false) {
        if (col !in 0 until g.n) return
        amp[col] = g.ampMax[col]
        vibMask = vibMask or (1 shl col)
        nodeU[col] = node
        pluckU[col] = u.coerceIn(node, g.uBridge)
        flash[col] = 1f
        energy = min(1.3f, energy + if (light) 0.14f else 0.38f)
        val d = g.dp
        addRing(u, v, 0f, 0.34f, 30f * d, 6, false)
        upG = g
        if (light && ++quiet % 4 != 0) { if (fxKind == GF_BOLTS) bAge[col] = 0f; return }
        when (fxKind) {
            GF_MOTES -> for (k in 0 until 5) {
                val a = rnd() * 6.2832f
                val sp = (14f + rnd() * 38f) * d
                addPart(0, u + (rnd() - 0.5f) * 18f * d, v + (rnd() - 0.5f) * 18f * d,
                    g.upU * (26f + rnd() * 40f) * d + cos(a) * sp, g.upV * (26f + rnd() * 40f) * d + sin(a) * sp,
                    1.3f + rnd() * 1.0f, (3.2f + rnd() * 4.2f) * d, 0)
            }
            GF_STARS -> for (k in 0 until 6) {
                val a = rnd() * 6.2832f
                val sp = (110f + rnd() * 170f) * d
                addPart(1, u, v, cos(a) * sp + g.upU * 60f * d, sin(a) * sp + g.upV * 60f * d, 0.55f + rnd() * 0.40f, (6f + rnd() * 6f) * d, (rnd() * 5f).toInt())
            }
            GF_SMOKE -> {
                for (k in 0 until 3) addPart(2, u + (rnd() - 0.5f) * 14f * d, v + (rnd() - 0.5f) * 14f * d,
                    g.upU * (34f + rnd() * 44f) * d + (rnd() - 0.5f) * 20f * d, g.upV * (34f + rnd() * 44f) * d + (rnd() - 0.5f) * 20f * d,
                    1.0f + rnd() * 0.7f, (13f + rnd() * 9f) * d, 0)
                for (k in 0 until 3) spark(g, u, v, 140f, 300f, 0.30f, 0.30f)
            }
            GF_SPARKS -> for (k in 0 until 11) spark(g, u, v, 220f, 520f, 0.35f, 0.40f)
            GF_BOLTS -> {
                bAge[col] = 0f
                for (k in 0 until 6) spark(g, u, v, 260f, 640f, 0.18f, 0.22f)
            }
            GF_RIPPLES -> {
                val c = (rnd() * 6f).toInt()
                addRing(u, v, 0f, 0.80f, 72f * d, c, true)
                addRing(u, v, -0.14f, 0.80f, 72f * d, (c + 2) % 6, true)
                for (k in 0 until 3) {
                    val a = rnd() * 6.2832f
                    val sp = (90f + rnd() * 130f) * d
                    addPart(1, u, v, cos(a) * sp, sin(a) * sp, 0.6f + rnd() * 0.4f, (5f + rnd() * 5f) * d, (rnd() * 6f).toInt())
                }
            }
            GF_PETALS -> for (k in 0 until 5) {
                val a = rnd() * 6.2832f
                val sp = (70f + rnd() * 120f) * d
                addPart(4, u, v, cos(a) * sp + g.upU * 90f * d, sin(a) * sp + g.upV * 90f * d, 1.2f + rnd() * 0.8f, (7f + rnd() * 5f) * d, (rnd() * 4f).toInt())
            }
            else -> {
                addRing(u, v, 0f, 0.62f, 88f * d, col % 6, true)
                energy = min(1.3f, energy + 0.25f)
            }
        }
        upG = g
    }

    private var upG: GuitarGeom? = null

    private fun spark(g: GuitarGeom, u: Float, v: Float, s0: Float, s1: Float, l0: Float, l1: Float) {
        val a = rnd() * 6.2832f
        val sp = (s0 + rnd() * (s1 - s0)) * g.dp
        addPart(3, u, v, cos(a) * sp + g.upU * 150f * g.dp, sin(a) * sp + g.upV * 150f * g.dp, l0 + rnd() * l1, (1.6f + rnd() * 1.6f) * g.dp, 0)
    }

    private fun addPart(kind: Int, u: Float, v: Float, vu: Float, vv: Float, life: Float, size: Float, col: Int) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until GUITAR_PARTS) {
            if (pKind[i] < 0) { slot = i; break }
            val a = pAge[i] / pLife[i]
            if (a > oldest) { oldest = a; slot = i }
        }
        pKind[slot] = kind; pU[slot] = u; pV[slot] = v; pVu[slot] = vu; pVv[slot] = vv
        pAge[slot] = 0f; pLife[slot] = life; pSize[slot] = size; pCol[slot] = col
        pRot[slot] = rnd() * 360f; pSpinV[slot] = (rnd() - 0.5f) * 420f
    }

    private fun addRing(u: Float, v: Float, age: Float, life: Float, size: Float, col: Int, thick: Boolean) {
        var slot = 0
        var oldest = -9f
        for (i in 0 until GUITAR_RINGS) {
            if (!rOn[i]) { slot = i; break }
            if (rAge[i] > oldest) { oldest = rAge[i]; slot = i }
        }
        rOn[slot] = true; rU[slot] = u; rV[slot] = v; rAge[slot] = age; rLife[slot] = life
        rSize[slot] = size; rCol[slot] = col; rThick[slot] = thick
    }

    /** Avance d'une image. */
    fun step(dt: Float) {
        time += dt
        val g = upG
        for (i in 0 until GUITAR_MAX_STRINGS) {
            val a = amp[i]
            if (a > 0f) {
                // les cordes graves sonnent plus longtemps et battent plus lentement
                val f = i / (GUITAR_MAX_STRINGS - 1f)
                val tau = ring * (1f - 0.45f * f)
                val na = a * exp(-dt / tau)
                if (na < 0.25f) { amp[i] = 0f; vibMask = vibMask and (1 shl i).inv() } else amp[i] = na
                phase[i] += dt * 6.2832f * (7.5f + 7f * f)
                if (phase[i] > 6283.2f) phase[i] -= 6283.2f
            }
            if (flash[i] > 0f) { val nf = flash[i] * exp(-dt * 7f); flash[i] = if (nf < 0.01f) 0f else nf }
            if (bAge[i] < 9f) bAge[i] += dt
        }
        energy *= exp(-dt * 2.4f)
        if (energy < 0.004f) energy = 0f
        for (s in 0 until GUITAR_MAX_FINGERS) {
            if (fOn[s] || fAlpha[s] > 0f) {
                // la pastille arrive avec un petit rebond
                var p = fPop[s]
                var v = fVel[s]
                var left = dt
                while (left > 0f) {
                    val h = if (left < 0.004f) left else 0.004f
                    v += (900f * (1f - p) - 2f * 0.42f * 30f * v) * h
                    p += v * h
                    left -= h
                }
                fPop[s] = p; fVel[s] = v
                if (!fOn[s]) { val na = fAlpha[s] - dt * 4.2f; fAlpha[s] = if (na < 0f) 0f else na }
            }
        }
        for (k in trAge.indices) if (trAge[k] < 9f) trAge[k] += dt
        val gu = if (g != null) -g.upU else 1f
        val gv = if (g != null) -g.upV else 0f
        val dpx = g?.dp ?: 1f
        for (i in 0 until GUITAR_PARTS) {
            val kind = pKind[i]
            if (kind < 0) continue
            pAge[i] += dt
            if (pAge[i] >= pLife[i]) { pKind[i] = -1; continue }
            when (kind) {
                0 -> { // poussière : flotte, portée par un courant d'air lent
                    val d = exp(-1.2f * dt)
                    pVu[i] = pVu[i] * d + sin(time * 1.7f + i) * 6f * dpx * dt
                    pVv[i] = pVv[i] * d + cos(time * 1.3f + i * 1.7f) * 6f * dpx * dt
                }
                1 -> { val d = exp(-3.2f * dt); pVu[i] *= d; pVv[i] *= d }
                2 -> { val d = exp(-0.9f * dt); pVu[i] *= d; pVv[i] *= d }
                3 -> { // étincelle : retombe
                    val d = exp(-1.6f * dt)
                    pVu[i] = pVu[i] * d + gu * 900f * dpx * dt
                    pVv[i] = pVv[i] * d + gv * 900f * dpx * dt
                }
                else -> { // pétale : freine puis descend en se balançant
                    val d = exp(-2.4f * dt)
                    pVu[i] = pVu[i] * d + gu * 150f * dpx * dt + gv * sin(time * 3f + i) * 60f * dpx * dt
                    pVv[i] = pVv[i] * d + gv * 150f * dpx * dt + gu * sin(time * 3f + i) * 60f * dpx * dt
                }
            }
            pU[i] += pVu[i] * dt
            pV[i] += pVv[i] * dt
            pRot[i] += pSpinV[i] * dt
        }
        for (i in 0 until GUITAR_RINGS) {
            if (!rOn[i]) continue
            rAge[i] += dt
            if (rAge[i] >= rLife[i]) rOn[i] = false
        }
    }

    /** Déplacement de la corde [i] au ventre, à cet instant. */
    fun sway(i: Int): Float = amp[i] * cos(phase[i])

    /** Vrai s'il reste un effet visible (hors animations permanentes). */
    fun busy(): Boolean {
        for (i in 0 until GUITAR_MAX_STRINGS) if (amp[i] > 0f || flash[i] > 0f || bAge[i] < GUITAR_BOLT_S) return true
        for (s in 0 until GUITAR_MAX_FINGERS) if (fOn[s] || fAlpha[s] > 0f) return true
        for (k in trAge.indices) if (trAge[k] < GUITAR_TRAIL_S) return true
        for (i in 0 until GUITAR_PARTS) if (pKind[i] >= 0) return true
        for (i in 0 until GUITAR_RINGS) if (rOn[i]) return true
        return abs(energy) > 0f
    }
}

/** L'instrument complet, animé par [fx]. [geom] est partagé avec le toucher. */
@Composable
internal fun GuitarStage(look: GuitarLook, typeId: String, strings: Int, frets: Int, fx: GuitarFx, geom: GuitarGeom, panel: GuitarPanel, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val skin = remember { GuitarSkin() }
    fx.fxKind = look.fx
    fx.ring = look.ring
    LaunchedEffect(fx, look) {
        var last = 0L
        var wasLive = true
        val onFrame: (Long) -> Unit = { now ->
            val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.034f)
            last = now
            fx.step(dt)
            // au repos rien n'est redessiné : seuls un effet en cours, la peinture qui tourne ou le
            // reflet qui passe sur le vernis réveillent les calques animés
            val live = fx.busy() || look.fx == GF_RIPPLES || (fx.time % GUITAR_SHEEN_EVERY) < GUITAR_SHEEN_S + 0.1f
            if (live || wasLive) fx.tick++
            wasLive = live
        }
        while (true) withFrameNanos(onFrame)
    }
    Box(modifier) {
        Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            with(skin) { drawUnder() }
        }
        Canvas(Modifier.matchParentSize()) {
            fx.tick
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            with(skin) { drawMid(fx) }
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            with(skin) { drawOver() }
        }
        // boutons et sélecteur : redessinés seulement quand on y touche
        Canvas(Modifier.matchParentSize()) {
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            val at = geom.panel
            for (k in 0 until at.count) drawGuitarKnob(Offset(geom.xOf(at.u[k], at.v[k]), geom.yOf(at.u[k], at.v[k])), at.r, density, look, panel.controls.knobs[k].effect, panel.value(k))
            if (at.hasLever) {
                val c = Offset(geom.xOf(at.leverU, at.leverV), geom.yOf(at.leverU, at.leverV))
                // couché, la bande sous les cordes est basse : la tirette se couche aussi
                if (geom.land) rotate(90f, c) { drawGuitarLever(c, density, look, panel.lever) } else drawGuitarLever(c, density, look, panel.lever)
            }
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val mask = fx.vibMask
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            with(skin) { drawStrings(mask) }
        }
        Canvas(Modifier.matchParentSize()) {
            fx.tick
            skin.ensure(geom, size.width, size.height, strings, frets, density, look, typeId)
            with(skin) { drawLive(fx) }
        }
    }
}
