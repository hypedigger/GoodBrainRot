package com.goodbrainrot.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Xylophone : la vie de l'instrument (lames qui plongent, se balancent et vibrent, étincelles,
// baguettes, ondes, traînées, « fièvre »). Tout vit dans des tableaux de taille fixe que le toucher
// modifie directement : aucune recomposition, et rien n'est alloué pendant qu'on joue.
//
// Deux repères :
//  - l'« espace instrument » (u, v) : les lames sont côte à côte le long de u, leur longueur suit v.
//    En paysage c'est l'écran tel quel ; en portrait l'instrument est transposé (u = y, v = x) : les
//    lames s'empilent, la plus longue en haut. La lumière vient d'en haut à gauche dans les deux cas
//    (la transposition conserve cette diagonale).
//  - l'écran (x, y) : étincelles (elles retombent vers le bas), baguettes, traînées.
// ---------------------------------------------------------------------------------------------

internal const val XY_BARS = 8
internal const val XY_FINGERS = 10
internal const val XY_MAX_RINGS = 28
internal const val XY_MAX_SPARKS = 240
internal const val XY_MAX_MALLETS = 10
internal const val XY_MAX_ARCS = 10
internal const val XY_MAX_WAVES = 4
internal const val XY_TRAIL_PTS = 24
internal const val XY_RAINBOW = 24

internal const val XY_RING_S = 0.70f      // durée d'un anneau de choc
internal const val XY_BEAM_S = 0.60f      // durée des jets de lumière aux bouts de la lame
internal const val XY_MALLET_S = 0.46f    // durée du rebond de la baguette
internal const val XY_ARC_S = 0.55f       // durée d'un arc d'accord
internal const val XY_TRAIL_S = 0.55f     // durée de vie d'un point de traînée

/** Position des chevilles, en fraction de la longueur de la lame depuis chaque bout (nœuds de vibration). */
internal const val XY_PIN = 0.20f

/** Couleur d'une particule : 0..7 = celle de la lame, 8 = blanc, 9 et plus = arc-en-ciel. */
internal const val XY_COL_WHITE = 8
internal const val XY_COL_RAINBOW = 9

/** Placement des lames, commun au dessin et au toucher. */
internal class XyloLayout {
    var cw = 0f; private set          // canevas (écran)
    var ch = 0f; private set
    var dp = 1f; private set
    var transposed = false; private set
    var iw = 1f; private set          // espace instrument
    var ih = 1f; private set
    var u0 = 0f; private set
    var pitch = 1f; private set
    var bw = 1f; private set
    var gap = 0f; private set
    var cy = 0f; private set
    var lmax = 1f; private set
    val left = FloatArray(XY_BARS)
    val top = FloatArray(XY_BARS)
    val len = FloatArray(XY_BARS)

    /** Renvoie vrai si la géométrie a changé. */
    fun set(w: Float, h: Float, density: Float): Boolean {
        if (w == cw && h == ch && density == dp) return false
        cw = w; ch = h; dp = density
        transposed = h > w
        iw = if (transposed) h else w
        ih = if (transposed) w else h
        val padU = 20f * density
        gap = 10f * density
        u0 = padU
        pitch = (iw - padU * 2f + gap) / XY_BARS
        bw = (pitch - gap).coerceAtLeast(1f)
        // un peu d'air côté ombre (elle tombe vers le bas et la droite de l'écran)
        val padA = 13f * density
        val padB = 20f * density
        lmax = (ih - padA - padB).coerceAtLeast(1f)
        cy = padA + lmax / 2f
        for (i in 0 until XY_BARS) {
            left[i] = u0 + i * pitch
            len[i] = lmax * (1f - i * 0.055f)   // de plus en plus courte vers l'aigu (comme avant)
            top[i] = cy - len[i] / 2f
        }
        return true
    }

    /** Lame sous le point : les interstices et les marges appartiennent à la lame la plus proche (aucune zone morte). */
    fun barAt(x: Float, y: Float): Int {
        val u = if (transposed) y else x
        return ((u - u0 + gap / 2f) / pitch).toInt().coerceIn(0, XY_BARS - 1)
    }

    fun toU(x: Float, y: Float) = if (transposed) y else x
    fun toV(x: Float, y: Float) = if (transposed) x else y
    fun toX(u: Float, v: Float) = if (transposed) v else u
    fun toY(u: Float, v: Float) = if (transposed) u else v

    /** Demi-écart des deux montants du cadre à l'abscisse [u] (ils convergent vers l'aigu). */
    fun railHalf(u: Float): Float {
        val i = (u - (u0 + bw / 2f)) / pitch
        return lmax * (1f - i * 0.055f) * (0.5f - XY_PIN)
    }
}

internal class XyloFx {
    val lay = XyloLayout()

    // --- lames ---
    val z = FloatArray(XY_BARS)             // plongée : 0 = repos, 1 = enfoncée ; négatif = rebond au-dessus
    private val zv = FloatArray(XY_BARS)
    val rock = FloatArray(XY_BARS)          // balancement sur les cordelettes (−1..1)
    private val rockV = FloatArray(XY_BARS)
    val ring = FloatArray(XY_BARS)          // vibration visible : 1 à la frappe, s'éteint avec la note
    val glow = FloatArray(XY_BARS)          // lumière de la lame
    val su = FloatArray(XY_BARS)            // point frappé (espace instrument)
    val sv = FloatArray(XY_BARS)
    val sAge = FloatArray(XY_BARS) { 99f }  // temps depuis la dernière frappe
    val sPow = FloatArray(XY_BARS) { 1f }   // force de l'éclat : plus discret quand le doigt glisse
    val beam = FloatArray(XY_BARS) { 99f }  // âge des jets de lumière aux bouts
    private val held = IntArray(XY_BARS)
    private val hitT = FloatArray(XY_BARS) { -9f }   // heure de la dernière frappe franche (accords)

    // --- anneaux de choc (espace instrument) ---
    val rgBar = IntArray(XY_MAX_RINGS) { -1 }
    val rgU = FloatArray(XY_MAX_RINGS)
    val rgV = FloatArray(XY_MAX_RINGS)
    val rgAge = FloatArray(XY_MAX_RINGS)
    val rgSize = FloatArray(XY_MAX_RINGS)

    // --- particules (écran) ---
    val spKind = IntArray(XY_MAX_SPARKS) { -1 }   // 0 étoile, 1 bille, 2 note, 3 confetti
    val spCol = IntArray(XY_MAX_SPARKS)
    val spX = FloatArray(XY_MAX_SPARKS)
    val spY = FloatArray(XY_MAX_SPARKS)
    val spAge = FloatArray(XY_MAX_SPARKS)
    val spLife = FloatArray(XY_MAX_SPARKS)
    val spSize = FloatArray(XY_MAX_SPARKS)
    val spRot = FloatArray(XY_MAX_SPARKS)
    private val spVx = FloatArray(XY_MAX_SPARKS)
    private val spVy = FloatArray(XY_MAX_SPARKS)
    private val spSpin = FloatArray(XY_MAX_SPARKS)
    private val spG = FloatArray(XY_MAX_SPARKS)

    // --- baguettes (écran) ---
    val mlBar = IntArray(XY_MAX_MALLETS) { -1 }
    val mlX = FloatArray(XY_MAX_MALLETS)
    val mlY = FloatArray(XY_MAX_MALLETS)
    val mlAge = FloatArray(XY_MAX_MALLETS)
    val mlDir = FloatArray(XY_MAX_MALLETS)   // inclinaison du manche (−1 gauche … 1 droite)

    // --- arcs d'accord (espace instrument) ---
    val arOn = BooleanArray(XY_MAX_ARCS)
    val arU1 = FloatArray(XY_MAX_ARCS)
    val arV1 = FloatArray(XY_MAX_ARCS)
    val arU2 = FloatArray(XY_MAX_ARCS)
    val arV2 = FloatArray(XY_MAX_ARCS)
    val arAge = FloatArray(XY_MAX_ARCS)
    val arA = IntArray(XY_MAX_ARCS)
    val arB = IntArray(XY_MAX_ARCS)

    // --- vagues de couleur (espace instrument, le long de u) ---
    val wvOn = BooleanArray(XY_MAX_WAVES)
    val wvU = FloatArray(XY_MAX_WAVES)
    val wvDir = FloatArray(XY_MAX_WAVES)
    val wvAge = FloatArray(XY_MAX_WAVES)
    private val wvNext = IntArray(XY_MAX_WAVES)   // prochaine lame à allumer

    // --- traînées de glissando (écran), un anneau de points par doigt ---
    val trX = FloatArray(XY_FINGERS * XY_TRAIL_PTS)
    val trY = FloatArray(XY_FINGERS * XY_TRAIL_PTS)
    val trT = FloatArray(XY_FINGERS * XY_TRAIL_PTS) { -9f }
    val trHead = IntArray(XY_FINGERS)
    val trCount = IntArray(XY_FINGERS)
    private val trOn = BooleanArray(XY_FINGERS)

    /** Lu par les canevas : chaque changement redessine (sans recomposer). */
    var tick by mutableIntStateOf(0)
    var time = 0f; private set
    var real = false
    /**
     * Mode leçon : une frappe éclaire sa seule lame (halo resserré, petite gerbe), sans fièvre,
     * sans vague ni bouquet — l'enfant doit voir exactement quelle lame a sonné.
     */
    var lesson = false

    /** Énergie accumulée en jouant ; [fever] en est la version lissée (0..1) que suit le décor. */
    private var energy = 0f
    var fever = 0f; private set
    /**
     * Retenue des effets lumineux quand beaucoup de lames brillent à la fois (1 = plein éclat) :
     * une frappe seule claque, un déluge de doigts reste lisible — les lames ne sont jamais noyées.
     */
    var ease = 1f; private set
    /** Petite respiration du décor à chaque frappe (douce : jamais de flash). */
    var pulse = 0f; private set
    private var calm = 9f
    private var finaleT = -99f
    private var rain = 0f

    private var runLast = -1
    private var runDir = 0
    private var runLen = 0
    private var runT = -9f
    private var waveT = -9f
    private var seed = 0x1D872B41

    private fun rnd(): Float {
        seed = seed * 1664525 + 1013904223
        return ((seed ushr 8) and 0xFFFF) / 65535f
    }

    /** Donne sa taille à l'instrument ; si elle change (rotation), les effets en cours sont oubliés. */
    fun layout(w: Float, h: Float, density: Float) {
        if (lay.set(w, h, density)) reset()
    }

    fun reset() {
        z.fill(0f); zv.fill(0f); rock.fill(0f); rockV.fill(0f); ring.fill(0f); glow.fill(0f)
        sAge.fill(99f); beam.fill(99f); held.fill(0); hitT.fill(-9f)
        rgBar.fill(-1); spKind.fill(-1); mlBar.fill(-1); arOn.fill(false); wvOn.fill(false)
        trCount.fill(0); trOn.fill(false)
        energy = 0f; fever = 0f; pulse = 0f; runLast = -1; runLen = 0
    }

    // ------------------------------------------------------------------ toucher

    /** Un doigt se pose (ou arrive en glissant : [slide]) sur la lame [bar], au point écran ([x], [y]). */
    fun strike(bar: Int, x: Float, y: Float, slide: Boolean, finger: Int) {
        if (bar !in 0 until XY_BARS) return
        val d = lay.dp
        val l = lay.left[bar]
        val t = lay.top[bar]
        val ln = lay.len[bar]
        val cu = lay.toU(x, y).coerceIn(l + lay.bw * 0.22f, l + lay.bw * 0.78f)
        val cv = lay.toV(x, y).coerceIn(t + lay.bw * 0.30f, t + ln - lay.bw * 0.30f)
        su[bar] = cu; sv[bar] = cv; sAge[bar] = 0f; beam[bar] = 0f
        sPow[bar] = if (slide) 0.5f else 1f
        held[bar]++
        // la lame part tout de suite : l'image dessinée avec le toucher la montre déjà enfoncée
        if (z[bar] < 0.34f) z[bar] = 0.34f
        zv[bar] += if (slide) 4.5f else 8f
        // frappée loin du milieu, elle bascule sur ses cordelettes
        val off = ((cv - (t + ln / 2f)) / (ln / 2f)).coerceIn(-1f, 1f)
        rockV[bar] += off * 16f + (rnd() - 0.5f) * 3f
        ring[bar] = 1f
        glow[bar] = if (lesson) 1f else 1.4f
        if (!lesson) addRing(cu, cv, bar, 1f)
        val sx = lay.toX(cu, cv)
        val sy = lay.toY(cu, cv)
        if (lesson) {
            // ni onde de choc, ni maillet, ni fièvre : seule la lame frappée s'allume (+ quelques étincelles)
            burst(sx, sy, bar, 4, 0.5f, false)
            hitT[bar] = time
            tick++
            return
        }
        val hot = fever > 0.6f
        burst(sx, sy, bar, (if (slide) 4 else 9) + (if (hot) 3 else 0), 1f, hot)
        if (!slide) addMallet(sx, sy, bar)

        energy = min(1.2f, energy + (if (slide) 0.034f else 0.05f))
        pulse = min(1f, pulse + 0.30f)
        calm = 0f

        // --- gamme rapide ou glissando : une vague de couleur file devant le doigt ---
        if (runLast >= 0 && abs(bar - runLast) == 1 && time - runT < 0.34f) {
            val dir = bar - runLast
            if (dir == runDir) runLen++ else { runDir = dir; runLen = 2 }
        } else { runLen = 1; runDir = 0 }
        runLast = bar; runT = time
        if (runLen >= 4 && time - waveT > 0.85f) {
            waveT = time
            addWave(l + lay.bw / 2f, runDir.toFloat(), bar + runDir)
            energy = min(1.2f, energy + 0.07f)
        }
        if (slide && finger in 0 until XY_FINGERS) trOn[finger] = true

        // --- accord : des doigts posés presque en même temps sur d'autres lames ---
        if (!slide) {
            var mates = 0
            var mu = cu
            var mv = cv
            for (o in 0 until XY_BARS) {
                if (o == bar || time - hitT[o] > 0.085f || held[o] <= 0) continue
                mates++
                mu += su[o]; mv += sv[o]
                addArc(cu, cv, su[o], sv[o], bar, o)
            }
            hitT[bar] = time
            if (mates > 0) {
                val k = mates + 1
                mu /= k; mv /= k
                addRing(mu, mv, bar, 1.35f + 0.15f * mates)
                burst(lay.toX(mu, mv), lay.toY(mu, mv), XY_COL_RAINBOW, 6 + 4 * mates, 1.45f, true)
                energy = min(1.2f, energy + 0.05f * k)
                pulse = min(1f, pulse + 0.25f)
            }
        }
        // --- fièvre au maximum : bouquet final (une fois, puis on laisse retomber) ---
        if (energy >= 1.12f && time - finaleT > 7f) {
            finaleT = time
            energy = 0.86f
            val mid = lay.u0 + lay.pitch * XY_BARS / 2f
            addWave(mid, 1f, XY_BARS / 2)
            addWave(mid, -1f, XY_BARS / 2 - 1)
            for (i in 0 until XY_BARS) {
                val bu = lay.left[i] + lay.bw / 2f
                burst(lay.toX(bu, lay.cy), lay.toY(bu, lay.cy), XY_COL_RAINBOW + i * 3, 7, 1.7f, true)
            }
        }
        tick++
    }

    /** Le doigt [finger] vient de se poser : sa traînée repart de zéro. */
    fun fingerDown(finger: Int) {
        if (finger !in 0 until XY_FINGERS) return
        trCount[finger] = 0; trOn[finger] = false
    }

    /** Le doigt [finger] a bougé : on nourrit sa traînée (elle n'apparaît qu'une fois le glissando lancé). */
    fun fingerMove(finger: Int, x: Float, y: Float) {
        if (finger !in 0 until XY_FINGERS || !trOn[finger]) return
        val base = finger * XY_TRAIL_PTS
        if (trCount[finger] > 0) {
            val last = base + (trHead[finger] + XY_TRAIL_PTS - 1) % XY_TRAIL_PTS
            val dx = x - trX[last]
            val dy = y - trY[last]
            if (dx * dx + dy * dy < 170f * lay.dp * lay.dp) return
        }
        val h = trHead[finger]
        trX[base + h] = x; trY[base + h] = y; trT[base + h] = time
        trHead[finger] = (h + 1) % XY_TRAIL_PTS
        if (trCount[finger] < XY_TRAIL_PTS) trCount[finger]++
    }

    fun release(bar: Int) {
        if (bar !in 0 until XY_BARS) return
        if (held[bar] > 0) held[bar]--
    }

    fun releaseAll() { held.fill(0) }

    fun isHeld(bar: Int): Boolean = bar in 0 until XY_BARS && held[bar] > 0

    // ------------------------------------------------------------------ naissances

    private fun addRing(u: Float, v: Float, bar: Int, size: Float) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until XY_MAX_RINGS) {
            if (rgBar[i] < 0) { slot = i; break }
            if (rgAge[i] > oldest) { oldest = rgAge[i]; slot = i }
        }
        rgBar[slot] = bar; rgU[slot] = u; rgV[slot] = v; rgAge[slot] = 0f; rgSize[slot] = size
    }

    private fun addMallet(x: Float, y: Float, bar: Int) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until XY_MAX_MALLETS) {
            if (mlBar[i] < 0) { slot = i; break }
            if (mlAge[i] > oldest) { oldest = mlAge[i]; slot = i }
        }
        mlBar[slot] = bar; mlX[slot] = x; mlY[slot] = y; mlAge[slot] = 0f
        // main gauche à gauche de l'écran, main droite à droite
        mlDir[slot] = ((x - lay.cw / 2f) / (lay.cw / 2f)).coerceIn(-1f, 1f) * 0.55f + (rnd() - 0.5f) * 0.2f
    }

    private fun addArc(u1: Float, v1: Float, u2: Float, v2: Float, a: Int, b: Int) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until XY_MAX_ARCS) {
            if (!arOn[i]) { slot = i; break }
            if (arAge[i] > oldest) { oldest = arAge[i]; slot = i }
        }
        arOn[slot] = true; arU1[slot] = u1; arV1[slot] = v1; arU2[slot] = u2; arV2[slot] = v2
        arAge[slot] = 0f; arA[slot] = a; arB[slot] = b
    }

    private fun addWave(u: Float, dir: Float, next: Int) {
        var slot = 0
        var oldest = -1f
        for (i in 0 until XY_MAX_WAVES) {
            if (!wvOn[i]) { slot = i; break }
            if (wvAge[i] > oldest) { oldest = wvAge[i]; slot = i }
        }
        wvOn[slot] = true; wvU[slot] = u; wvDir[slot] = dir; wvAge[slot] = 0f; wvNext[slot] = next
    }

    private fun sparkSlot(): Int {
        var slot = 0
        var oldest = -1f
        for (i in 0 until XY_MAX_SPARKS) {
            if (spKind[i] < 0) return i
            val a = spAge[i] / spLife[i]
            if (a > oldest) { oldest = a; slot = i }
        }
        return slot
    }

    /** Gerbe d'étincelles, de billes et de petites notes qui jaillit du point frappé. */
    private fun burst(x: Float, y: Float, col: Int, count: Int, power: Float, rainbow: Boolean) {
        val d = lay.dp
        for (k in 0 until count) {
            val s = sparkSlot()
            val a = rnd() * 6.2832f
            val sp = (110f + rnd() * 330f) * d * power
            val r = rnd()
            spKind[s] = if (r < 0.42f) 0 else if (r < 0.70f) 1 else if (r < 0.86f) 2 else 3
            spCol[s] = when {
                rnd() < 0.30f -> XY_COL_WHITE
                rainbow && rnd() < 0.55f -> XY_COL_RAINBOW + (rnd() * XY_RAINBOW).toInt()
                col >= XY_COL_RAINBOW -> col + (rnd() * 4f).toInt()
                else -> col
            }
            spX[s] = x + cos(a) * 8f * d
            spY[s] = y + sin(a) * 8f * d
            spVx[s] = cos(a) * sp
            spVy[s] = sin(a) * sp - 170f * d * power     // la gerbe part vers le haut
            spG[s] = 620f * d
            spAge[s] = 0f
            spLife[s] = 0.50f + rnd() * 0.45f
            spSize[s] = (if (spKind[s] == 2) 8f + rnd() * 4f else 4.5f + rnd() * 5.5f) * d
            spRot[s] = if (spKind[s] == 2) (rnd() - 0.5f) * 30f else rnd() * 90f
            spSpin[s] = if (spKind[s] == 2) (rnd() - 0.5f) * 60f else (rnd() - 0.5f) * 420f
        }
    }

    /** Pluie de fête : confettis, étoiles et notes qui descendent doucement quand la fièvre est haute. */
    private fun rainOne() {
        val d = lay.dp
        val s = sparkSlot()
        val r = rnd()
        spKind[s] = if (r < 0.45f) 3 else if (r < 0.75f) 0 else 2
        spCol[s] = if (rnd() < 0.2f) XY_COL_WHITE else XY_COL_RAINBOW + (rnd() * XY_RAINBOW).toInt()
        spX[s] = rnd() * lay.cw
        spY[s] = -70f * d
        spVx[s] = (rnd() - 0.5f) * 50f * d
        spVy[s] = (90f + rnd() * 110f) * d
        spG[s] = 45f * d
        spAge[s] = 0f
        spLife[s] = 2.2f + rnd() * 1.6f
        spSize[s] = (4.5f + rnd() * 4.5f) * d
        spRot[s] = if (spKind[s] == 2) (rnd() - 0.5f) * 30f else rnd() * 90f
        spSpin[s] = if (spKind[s] == 2) (rnd() - 0.5f) * 50f else (rnd() - 0.5f) * 300f
    }

    // ------------------------------------------------------------------ horloge

    fun step(dt: Float) {
        time += dt
        calm += dt
        val ringFade = exp(-dt / (if (real) 0.85f else 0.50f))
        val glowFade = exp(-5.2f * dt)
        for (i in 0 until XY_BARS) {
            val isHeld = held[i] > 0
            // ressort de la lame sur ses cordelettes : plonge, remonte au-dessus du repos, se pose
            val target = if (isHeld) 0.30f else 0f
            var zz = z[i]
            var v = zv[i]
            var rk = rock[i]
            var rv = rockV[i]
            var left = dt
            while (left > 0f) {
                val h = if (left < 0.004f) left else 0.004f
                v += (1150f * (target - zz) - 11.5f * v) * h
                zz += v * h
                rv += (-820f * rk - 7.5f * rv) * h
                rk += rv * h
                left -= h
            }
            if (!isHeld && abs(zz) < 0.002f && abs(v) < 0.02f) { zz = 0f; v = 0f }
            if (abs(rk) < 0.001f && abs(rv) < 0.01f) { rk = 0f; rv = 0f }
            z[i] = zz.coerceIn(-0.9f, 1.3f); zv[i] = v; rock[i] = rk.coerceIn(-1.2f, 1.2f); rockV[i] = rv
            val rg = ring[i] * ringFade
            ring[i] = if (rg < 0.01f) 0f else rg
            val g = glow[i]
            val floor = if (isHeld) (if (lesson) 0.80f else 0.42f) else 0f
            glow[i] = if (g > floor) { val ng = floor + (g - floor) * glowFade; if (ng < 0.012f) 0f else ng } else floor
            sAge[i] += dt
            beam[i] += dt
        }
        var lit = 0
        for (i in 0 until XY_BARS) if (glow[i] > 0.30f) lit++
        val wantEase = if (lesson) 0.45f else 1f / (1f + 0.22f * (lit - 1).coerceAtLeast(0))
        ease += (wantEase - ease) * (1f - exp(-9f * dt))
        for (i in 0 until XY_MAX_RINGS) {
            if (rgBar[i] < 0) continue
            rgAge[i] += dt
            if (rgAge[i] > XY_RING_S) rgBar[i] = -1
        }
        for (i in 0 until XY_MAX_MALLETS) {
            if (mlBar[i] < 0) continue
            mlAge[i] += dt
            if (mlAge[i] > XY_MALLET_S) mlBar[i] = -1
        }
        for (i in 0 until XY_MAX_ARCS) {
            if (!arOn[i]) continue
            arAge[i] += dt
            if (arAge[i] > XY_ARC_S) arOn[i] = false
        }
        // vagues : elles courent le long de l'instrument et réveillent chaque lame au passage
        val speed = lay.iw * 1.9f
        for (i in 0 until XY_MAX_WAVES) {
            if (!wvOn[i]) continue
            wvAge[i] += dt
            wvU[i] += wvDir[i] * speed * dt
            while (wvNext[i] in 0 until XY_BARS) {
                val b = wvNext[i]
                val c = lay.left[b] + lay.bw / 2f
                if ((wvDir[i] > 0f && wvU[i] < c) || (wvDir[i] < 0f && wvU[i] > c)) break
                if (glow[b] < 0.95f) glow[b] = 0.95f
                if (ring[b] < 0.45f) ring[b] = 0.45f
                zv[b] += 5f
                beam[b] = 0f
                if (sAge[b] > 0.5f) { su[b] = c; sv[b] = lay.cy; sAge[b] = 0.12f; sPow[b] = 0.5f }
                burst(lay.toX(c, lay.top[b] + lay.len[b] * 0.5f), lay.toY(c, lay.top[b] + lay.len[b] * 0.5f), b, 2, 0.8f, true)
                wvNext[i] = b + wvDir[i].toInt()
            }
            if (wvU[i] < -lay.pitch || wvU[i] > lay.iw + lay.pitch) wvOn[i] = false
        }
        val drag = exp(-1.7f * dt)
        val floorY = lay.ch + 40f * lay.dp
        for (i in 0 until XY_MAX_SPARKS) {
            if (spKind[i] < 0) continue
            spAge[i] += dt
            if (spAge[i] >= spLife[i] || spY[i] > floorY) { spKind[i] = -1; continue }
            spVx[i] *= drag
            spVy[i] = spVy[i] * drag + spG[i] * dt
            spX[i] += spVx[i] * dt
            spY[i] += spVy[i] * dt
            spRot[i] += spSpin[i] * dt
        }
        // fièvre : monte en jouant, retombe doucement dès qu'on s'arrête
        if (calm > 0.9f && energy > 0f) energy = (energy - 0.24f * dt).coerceAtLeast(0f)
        fever += (min(1f, energy) - fever) * (1f - exp(-2.6f * dt))
        if (fever < 0.002f) fever = 0f
        pulse *= exp(-3.4f * dt)
        if (pulse < 0.004f) pulse = 0f
        if (fever > 0.55f && lay.cw > 0f) {
            rain += (fever - 0.55f) * 46f * dt
            while (rain >= 1f) { rain -= 1f; rainOne() }
        }
    }

    /** Position (0..1) d'un point de traînée dans sa vie, ou -1 s'il est éteint. */
    fun trailAge(index: Int): Float {
        val a = (time - trT[index]) / XY_TRAIL_S
        return if (a < 0f || a >= 1f) -1f else a
    }
}
