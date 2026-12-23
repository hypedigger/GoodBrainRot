package com.goodbrainrot.app.ui.matter

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « La boîte à matières » : les règles des matières, sans rien d'Android ni de dessin (vérifiées par MatterSimTest).
//
// Le bac est une grille de colonnes. Dans chaque colonne, de bas en haut : la roche, le sable, la lave, l'eau, la glace,
// la neige. Le sable s'éboule dès que sa pente dépasse ce qu'il peut tenir, l'eau s'écoule par les faces des colonnes
// (équations des eaux peu profondes simplifiées), la lave rampe. La chaleur passe de colonne en colonne et décide des
// changements : l'eau gèle, fond, s'évapore ; la lave durcit ; le sable très chauffé devient du verre.
// Longueurs : le bac fait 3 sur 4. Aucune allocation après la construction.
// ===========================================================================

internal const val BOX_W = 3f
internal const val BOX_D = 4f
/** Hauteur des parois : l'eau qui dépasse déborde, le sable n'y monte plus. */
internal const val BOX_H = 0.92f
/** Épaisseur du sable d'une boîte vide. */
internal const val BED = 0.17f

internal class MatterSim(val nx: Int, val nz: Int) {
    val n = nx * nz
    val dx = BOX_W / nx
    val cell = dx * (BOX_D / nz)

    val rock = FloatArray(n); val sand = FloatArray(n); val lava = FloatArray(n)
    val water = FloatArray(n); val ice = FloatArray(n); val snow = FloatArray(n)
    /** Couleur du sable de surface. */
    val cr = FloatArray(n); val cg = FloatArray(n); val cb = FloatArray(n)
    /** Pigments dissous dans l'eau, en quantité : cyan, magenta, jaune (ils se mélangent comme de la peinture). */
    val dc = FloatArray(n); val dm = FloatArray(n); val dy = FloatArray(n)
    /** Sable mouillé (0..1), chaleur (-1 gel .. 1 et plus, feu), chaleur de la lave, cuisson du sable, part de verre. */
    val wet = FloatArray(n); val temp = FloatArray(n); val hot = FloatArray(n); val bake = FloatArray(n); val glass = FloatArray(n)
    /** Croûte de lave durcie en surface : elle tient en place, tant que du sable ne la recouvre pas. */
    val stone = FloatArray(n)
    val foam = FloatArray(n)
    /** Grains en mouvement (pour les faire scintiller). */
    val stir = FloatArray(n)

    /** Débits de l'eau entre une colonne et sa voisine de droite, et celle de derrière. */
    private val fx = FloatArray(n); private val fz = FloatArray(n)
    val vx = FloatArray(n); val vz = FloatArray(n)
    private val base = FloatArray(n); private val keep = FloatArray(n); private val tmp = FloatArray(n)
    private val hold = FloatArray(n) { DRY }
    /** Chaque endroit tient un peu plus ou un peu moins : les tas n'ont pas d'arêtes. */
    private val rough = FloatArray(n) { val h = it * -1640531535; 2f - ROUGHEST + 2f * (ROUGHEST - 1f) * ((h xor (h ushr 13)) * 1274126177 ushr 16) / 65535f }

    // --- couches du sable le long des parois (le dessin qu'on voit à travers la vitre)
    val rim = 2 * (nx + nz)
    val strata = ByteArray(rim * LEVELS * 4)
    private val rimTop = IntArray(rim)
    var strataVersion = 0; private set

    /** Eau partie en vapeur, en attente dans le nuage. */
    var vapor = 0f
    var ticks = 0L; private set
    var anyWater = false; private set
    var anyLava = false; private set
    var anyHeat = false; private set
    var anyDye = false; private set
    var anySnow = false; private set

    /** Ce qui vient d'arriver, pour les sons et les étincelles : type, x, z. Vidé par le lecteur. */
    val events = FloatArray(3 * 64); var eventCount = 0
    fun event(type: Int, x: Float, z: Float) {
        if (eventCount >= 64) return
        val o = eventCount++ * 3
        events[o] = type.toFloat(); events[o + 1] = x; events[o + 2] = z
    }

    private var seed = 20261223
    fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65536f }

    fun at(x: Float, z: Float): Int {
        val i = (x / dx).toInt().coerceIn(0, nx - 1); val k = (z / BOX_D * nz).toInt().coerceIn(0, nz - 1)
        return k * nx + i
    }
    fun xOf(i: Int) = (i % nx + 0.5f) * dx
    fun zOf(i: Int) = (i / nx + 0.5f) * BOX_D / nz

    fun ground(i: Int) = rock[i] + sand[i]
    /** Le dessus de tout, neige comprise. */
    fun top(i: Int) = rock[i] + sand[i] + lava[i] + water[i] + ice[i] + snow[i]

    /** Valeur lissée entre les quatre colonnes voisines. */
    inline fun sample(x: Float, z: Float, f: (Int) -> Float): Float {
        val u = (x / dx - 0.5f).coerceIn(0f, nx - 1.001f); val v = (z / BOX_D * nz - 0.5f).coerceIn(0f, nz - 1.001f)
        val i = u.toInt(); val k = v.toInt(); val a = u - i; val b = v - k; val o = k * nx + i
        return (f(o) * (1 - a) + f(o + 1) * a) * (1 - b) + (f(o + nx) * (1 - a) + f(o + nx + 1) * a) * b
    }

    // ------------------------------------------------------------------ verser
    /** Répartit [volume] en cloche de rayon [r] autour de (x, z) ; [f] reçoit la colonne et la hauteur à ajouter. */
    inline fun spread(x: Float, z: Float, r: Float, volume: Float, f: (Int, Float) -> Unit) {
        val dz = BOX_D / nz
        val i0 = max(0, ((x - r) / dx).toInt()); val i1 = min(nx - 1, ((x + r) / dx).toInt())
        val k0 = max(0, ((z - r) / dz).toInt()); val k1 = min(nz - 1, ((z + r) / dz).toInt())
        var sum = 0f
        for (k in k0..k1) for (i in i0..i1) sum += bell(x, z, r, i, k)
        if (sum <= 0f) { f(at(x, z), volume / cell); return }
        val q = volume / cell / sum
        for (k in k0..k1) for (i in i0..i1) { val w = bell(x, z, r, i, k); if (w > 0f) f(k * nx + i, w * q) }
    }
    fun bell(x: Float, z: Float, r: Float, i: Int, k: Int): Float {
        val a = (i + 0.5f) * dx - x; val b = (k + 0.5f) * BOX_D / nz - z
        val d = 1f - (a * a + b * b) / (r * r)
        return if (d <= 0f) 0f else d * d
    }

    fun tint(i: Int, r: Float, g: Float, b: Float, amount: Float) {
        val k = amount / (amount + SKIN)
        cr[i] += (r - cr[i]) * k; cg[i] += (g - cg[i]) * k; cb[i] += (b - cb[i]) * k
    }

    fun addSand(x: Float, z: Float, r: Float, volume: Float, red: Float, green: Float, blue: Float) = spread(x, z, r, volume) { i, h ->
        // le sable casse la glace et enfonce la neige : il tombe toujours au fond
        if (ice[i] > 0f) breakIce(i)
        if (snow[i] > 0f) { val s = min(snow[i], h * 2f); snow[i] -= s; wet[i] = min(1f, wet[i] + s * 6f) }
        if (rock[i] + sand[i] < BOX_H - 0.04f) {
            sand[i] += h; tint(i, red, green, blue, h); bury(i, h); stir[i] = 1f
            wet[i] *= 1f - h / (h + 0.03f)
        }
    }

    fun addWater(x: Float, z: Float, r: Float, volume: Float) = spread(x, z, r, volume) { i, h ->
        if (top(i) < BOX_H) { water[i] += h; foam[i] = min(1f, foam[i] + h * 14f); if (snow[i] > 0f) meltSnow(i, h) }
    }

    fun addDye(x: Float, z: Float, r: Float, c: Float, m: Float, y: Float) = spread(x, z, r, 0.0016f) { i, h ->
        // sans eau, la goutte colore le sable qu'elle touche
        if (water[i] > 0.004f) { dc[i] += c * h; dm[i] += m * h; dy[i] += y * h; anyDye = true }
        else if (snow[i] < 0.004f) { val k = min(0.3f, h * 6f); cr[i] += (1f - c - cr[i]) * k; cg[i] += (1f - m - cg[i]) * k; cb[i] += (1f - y - cb[i]) * k }
        wet[i] = min(1f, wet[i] + h * 3f)
    }

    fun addSnow(x: Float, z: Float, r: Float, volume: Float) = spread(x, z, r, volume) { i, h -> if (top(i) < BOX_H + 0.06f && lava[i] < 0.01f) snow[i] += h }

    fun addLava(x: Float, z: Float, r: Float, volume: Float) = spread(x, z, r, volume) { i, h ->
        if (top(i) < BOX_H) { hot[i] = (hot[i] * lava[i] + h) / (lava[i] + h); lava[i] += h; anyLava = true }
        if (ice[i] > 0f) breakIce(i)
        if (snow[i] > 0f) { vapor += snow[i] * SNOW_WATER * cell; snow[i] = 0f }
    }

    fun addHeat(x: Float, z: Float, r: Float, amount: Float) {
        anyHeat = true
        val dz = BOX_D / nz
        for (k in max(0, ((z - r) / dz).toInt())..min(nz - 1, ((z + r) / dz).toInt())) for (i in max(0, ((x - r) / dx).toInt())..min(nx - 1, ((x + r) / dx).toInt())) {
            val o = k * nx + i
            temp[o] = (temp[o] + bell(x, z, r, i, k) * amount).coerceIn(-1f, 1.35f)
        }
    }
    /** Une source qui garde sa chaleur (une flamme). */
    fun keepHot(x: Float, z: Float, r: Float, heat: Float) {
        anyHeat = true
        val dz = BOX_D / nz
        for (k in max(0, ((z - r) / dz).toInt())..min(nz - 1, ((z + r) / dz).toInt())) for (i in max(0, ((x - r) / dx).toInt())..min(nx - 1, ((x + r) / dx).toInt())) {
            val o = k * nx + i
            val h = bell(x, z, r, i, k) * heat
            if (h > temp[o]) temp[o] += (h - temp[o]) * 0.12f
        }
    }

    /** Creuse : le sable du milieu passe sur le bord du trou. Rien ne se perd. */
    fun dig(x: Float, z: Float, r: Float, rate: Float) {
        var taken = 0f; var red = 0f; var green = 0f; var blue = 0f; var damp = 0f
        spread(x, z, r, 1f) { i, _ ->
            val b = bell(x, z, r, i % nx, i / nx)
            if (ice[i] > 0f) breakIce(i)
            if (snow[i] > 0f) { val s = min(snow[i], 0.02f * b); snow[i] -= s; wet[i] = min(1f, wet[i] + s) }
            // la pelle émiette aussi la croûte et le verre
            if (stone[i] + glass[i] > 0.05f) {
                val m = min(rock[i], rate * b); rock[i] -= m; sand[i] += m
                if (stone[i] > glass[i]) tint(i, 0.42f, 0.38f, 0.44f, m) else tint(i, 0.62f, 0.90f, 0.84f, m)
                if (rock[i] < 0.004f) { stone[i] = 0f; glass[i] = 0f }
            }
            val m = min(sand[i], rate * b)
            if (m > 0f) { sand[i] -= m; taken += m; red += cr[i] * m; green += cg[i] * m; blue += cb[i] * m; damp += wet[i] * m; stir[i] = 1f }
        }
        if (taken <= 0f) return
        red /= taken; green /= taken; blue /= taken; damp /= taken
        // la couronne
        val dz = BOX_D / nz; val ro = r * 1.5f
        var sum = 0f
        for (pass in 0..1) for (k in max(0, ((z - ro) / dz).toInt())..min(nz - 1, ((z + ro) / dz).toInt())) for (i in max(0, ((x - ro) / dx).toInt())..min(nx - 1, ((x + ro) / dx).toInt())) {
            val a = (i + 0.5f) * dx - x; val b = (k + 0.5f) * dz - z; val d = sqrt(a * a + b * b)
            val w = 1f - abs(d - r * 1.18f) / (r * 0.32f)
            if (w <= 0f) continue
            if (pass == 0) sum += w
            else { val o = k * nx + i; val h = taken * w / sum; sand[o] += h; tint(o, red, green, blue, h); wet[o] += (damp - wet[o]) * h / (h + 0.02f); stir[o] = 1f }
        }
        if (sum <= 0f) spread(x, z, r, taken * cell) { i, h -> sand[i] += h }
    }

    fun addRock(x: Float, z: Float, r: Float, height: Float) {
        val dz = BOX_D / nz
        for (k in max(0, ((z - r) / dz).toInt())..min(nz - 1, ((z + r) / dz).toInt())) for (i in max(0, ((x - r) / dx).toInt())..min(nx - 1, ((x + r) / dx).toInt())) {
            val a = (i + 0.5f) * dx - x; val b = (k + 0.5f) * dz - z
            val d = 1f - (a * a + b * b) / (r * r)
            if (d > 0f) { val o = k * nx + i; rock[o] = max(0f, rock[o] + height * sqrt(d)) }
        }
    }

    /** Du sable tombe sur la croûte ou le verre : ils disparaissent dessous. */
    fun bury(i: Int, h: Float) { val k = max(0f, 1f - h / 0.006f); stone[i] *= k; glass[i] *= k }

    private fun breakIce(i: Int) {
        if (ice[i] > 0.012f && rnd() < 0.06f) event(CRACK, xOf(i), zOf(i))
        water[i] += ice[i]; ice[i] = 0f; foam[i] = 1f
    }
    private fun meltSnow(i: Int, amount: Float) {
        val s = min(snow[i], amount); snow[i] -= s; water[i] += s * SNOW_WATER; wet[i] = min(1f, wet[i] + s * 8f)
    }

    // ------------------------------------------------------------------ un pas (1/60 s)
    fun tick() {
        ticks++
        for (i in 0 until n) base[i] = rock[i] + sand[i]
        slide()
        if (anySnow) slideSnow()
        for (i in 0 until n) { base[i] = rock[i] + sand[i] + lava[i]; stir[i] *= 0.93f }
        if (anyLava) creep()
        // la glace flotte : elle pèse sur l'eau, dont le dessus reste plat en gelant
        for (i in 0 until n) base[i] = rock[i] + sand[i] + lava[i] + ice[i]
        if (anyWater || ticks % 8L == 0L) {
            // pas assez court pour que la vague la plus rapide ne saute jamais une colonne
            val sub = if (dx > 0.034f) 1 else 2
            repeat(sub) { flow(STEP / sub) }
        }
        if (anyHeat && ticks % 2L == 0L) diffuse()
        react((ticks % 2L).toInt())
        if (ticks % 4L == 0L) layers()
    }

    // --- éboulement
    private fun slide() {
        // un pas sur deux dans l'autre sens : aucune direction n'est favorisée
        val fwd = ticks % 2L == 0L
        slideAlong(1, 0, 1f, fwd); slideAlong(0, 1, 1f, fwd); slideAlong(1, 1, SQRT2, fwd); slideAlong(-1, 1, SQRT2, fwd)
    }
    private fun slideAlong(ox: Int, oz: Int, dist: Float, fwd: Boolean) {
        val base = base; val sand = sand; val hold = hold
        val o = oz * nx + ox; val lim = dx * dist
        val iFrom = if (ox < 0) 1 else 0; val iTo = if (ox > 0) nx - 2 else nx - 1
        val kTo = nz - 1 - oz
        for (k0 in 0..kTo) {
            val row = (if (fwd) k0 else kTo - k0) * nx
            for (i0 in iFrom..iTo) {
                val i = row + (if (fwd) i0 else iTo - (i0 - iFrom)); val j = i + o
                val d = base[i] - base[j]
                val src: Int; val dst: Int; val a: Float
                if (d >= 0f) { src = i; dst = j; a = d } else { src = j; dst = i; a = -d }
                val over = a - hold[src] * lim
                if (over <= 0f) continue
                val m = min(sand[src], over * 0.2f)
                if (m <= 0f) continue
                sand[src] -= m; base[src] -= m; sand[dst] += m; base[dst] += m
                if (m > 0.00002f) {
                    val q = m / (m + SKIN)
                    cr[dst] += (cr[src] - cr[dst]) * q; cg[dst] += (cg[src] - cg[dst]) * q; cb[dst] += (cb[src] - cb[dst]) * q
                    wet[dst] += (wet[src] - wet[dst]) * q
                    if (stone[dst] + glass[dst] > 0f) bury(dst, m)
                    val s = min(1f, m * 160f); if (s > stir[dst]) stir[dst] = s
                }
            }
        }
    }

    private fun slideSnow() {
        // quatre directions à tour de rôle : le tas reste rond
        val turn = (ticks % 4L).toInt()
        val ox = if (turn == 1) 0 else if (turn == 3) -1 else 1; val oz = if (turn == 0) 0 else 1
        val o = oz * nx + ox; val lim = SNOW_HOLD * dx * (if (turn < 2) 1f else SQRT2)
        val snow = snow
        var some = false
        for (k in 0 until nz - oz) for (i0 in (if (ox < 0) 1 else 0) until nx - (if (ox > 0) 1 else 0)) {
            val i = k * nx + i0; val j = i + o
            if (snow[i] <= 0f && snow[j] <= 0f) continue
            some = true
            val d = base[i] + water[i] + ice[i] + snow[i] - base[j] - water[j] - ice[j] - snow[j]
            val over = abs(d) - lim * rough[i]
            if (over <= 0f) continue
            if (d > 0f) { val m = min(snow[i], over * 0.24f); snow[i] -= m; snow[j] += m } else { val m = min(snow[j], over * 0.24f); snow[j] -= m; snow[i] += m }
        }
        if (!some && turn < 2) anySnow = false
    }

    // --- lave : épaisse, elle ne coule que tant qu'elle est chaude
    private fun creep() {
        var some = false
        for (axis in 0..1) {
            val o = if (axis == 0) 1 else nx
            for (k in 0 until nz - axis) for (i0 in 0 until nx - 1 + axis) {
                val i = k * nx + i0; val j = i + o
                if (lava[i] <= 0f && lava[j] <= 0f) continue
                some = true
                val d = base[i] - base[j]
                val s = if (d > 0f) i else j; val t = if (d > 0f) j else i
                val fluid = hot[s] * hot[s]
                val m = min(lava[s] * 0.2f, max(0f, abs(d) - 0.10f * dx) * 0.10f * fluid)
                if (m <= 0f) continue
                hot[t] = (hot[t] * lava[t] + hot[s] * m) / (lava[t] + m)
                lava[s] -= m; lava[t] += m; base[s] -= m; base[t] += m
            }
        }
        anyLava = some
    }

    // --- eau
    private fun flow(h: Float) {
        val nx = nx; val w = water; val fx = fx; val fz = fz; val keep = keep; val base = base
        val gh = GRAVITY * h / dx; val hx = h / dx
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0
            val wi = w[i]
            if (i0 < nx - 1) {
                val j = i + 1; val wj = w[j]
                if (wi <= 0f && wj <= 0f) fx[i] = 0f
                else {
                    val d = base[i] + wi - base[j] - wj
                    val up = if (d > 0f) wi else wj
                    val a = if (up < DEEP) up else DEEP
                    val drag = if (ice[i] + ice[j] > 0.01f) 0.9f else 1f - h * (0.7f + 0.016f / (up + 0.006f))
                    fx[i] = (fx[i] * (if (drag < 0f) 0f else drag)) + gh * d * a
                }
            }
            if (k < nz - 1) {
                val j = i + nx; val wj = w[j]
                if (wi <= 0f && wj <= 0f) fz[i] = 0f
                else {
                    val d = base[i] + wi - base[j] - wj
                    val up = if (d > 0f) wi else wj
                    val a = if (up < DEEP) up else DEEP
                    val drag = if (ice[i] + ice[j] > 0.01f) 0.9f else 1f - h * (0.7f + 0.016f / (up + 0.006f))
                    fz[i] = (fz[i] * (if (drag < 0f) 0f else drag)) + gh * d * a
                }
            }
        }
        // une colonne ne donne jamais plus que ce qu'elle a
        var some = false
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0
            var out = max(0f, fx[i]) + max(0f, fz[i])
            if (i0 > 0) out += max(0f, -fx[i - 1])
            if (k > 0) out += max(0f, -fz[i - nx])
            val q = out * hx
            keep[i] = if (q > w[i]) (if (q > 0f) w[i] / q else 0f) else 1f
            if (w[i] > 0f) some = true
        }
        anyWater = some
        val dye = anyDye
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0
            if (i0 < nx - 1 && fx[i] != 0f) move(fx, i, i + 1, hx, dye)
            if (k < nz - 1 && fz[i] != 0f) move(fz, i, i + nx, hx, dye)
        }
        if (dye) blend()
    }
    /** Les couleurs se répandent d'elles-mêmes dans l'eau, même immobile : deux gouttes voisines finissent mêlées. */
    private fun blend() {
        val q = min(0.2f, 0.011f * STEP / (dx * dx))
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0; val a = water[i]
            if (a <= 0.002f || ice[i] > 0f) continue
            for (side in 0..1) {
                if (if (side == 0) i0 == nx - 1 else k == nz - 1) continue
                val j = if (side == 0) i + 1 else i + nx; val b = water[j]
                if (b <= 0.002f || ice[j] > 0f || dc[i] + dm[i] + dy[i] + dc[j] + dm[j] + dy[j] < 1e-7f) continue
                val m = q * min(a, b); val u = m / a; val v = m / b
                val c = dc[i] * u - dc[j] * v; val e = dm[i] * u - dm[j] * v; val y = dy[i] * u - dy[j] * v
                dc[i] -= c; dc[j] += c; dm[i] -= e; dm[j] += e; dy[i] -= y; dy[j] += y
            }
        }
    }
    private fun move(f: FloatArray, i: Int, j: Int, hx: Float, dye: Boolean) {
        val s = if (f[i] > 0f) i else j; val t = if (f[i] > 0f) j else i
        f[i] *= keep[s]
        val m = min(water[s], abs(f[i]) * hx)
        if (m <= 0f) return
        if (dye) {
            val q = m / water[s]
            val a = dc[s] * q; val b = dm[s] * q; val c = dy[s] * q
            dc[s] -= a; dm[s] -= b; dy[s] -= c; dc[t] += a; dm[t] += b; dy[t] += c
        }
        water[s] -= m; water[t] += m
    }

    // --- chaleur
    private fun diffuse() {
        val t = temp; val u = tmp
        var some = false
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0; val c = t[i]
            val l = if (i0 > 0) t[i - 1] else c; val r = if (i0 < nx - 1) t[i + 1] else c
            val b = if (k > 0) t[i - nx] else c; val f = if (k < nz - 1) t[i + nx] else c
            val v = (c + 0.16f * (l + r + b + f - 4f * c)) * 0.991f
            u[i] = if (abs(v) < 0.004f) 0f else { some = true; v }
        }
        System.arraycopy(u, 0, t, 0, n)
        anyHeat = some
    }

    // --- ce que les matières se font entre elles (une rangée sur deux à chaque pas)
    private fun react(odd: Int) {
        val h = 2f * STEP
        for (k in odd until nz step 2) for (i0 in 0 until nx) {
            val i = k * nx + i0
            val t = temp[i]; var w = water[i]
            // vitesse de l'eau, écume
            if (w > 0.002f) {
                val a = (fx[i] + (if (i0 > 0) fx[i - 1] else 0f)) * 0.5f; val b = (fz[i] + (if (k > 0) fz[i - nx] else 0f)) * 0.5f
                val q = 1f / max(w, 0.02f)
                vx[i] = a * q; vz[i] = b * q
                val v = vx[i] * vx[i] + vz[i] * vz[i]
                foam[i] = min(1f, foam[i] * 0.955f + (if (v > 0.10f) (v - 0.10f) * 0.22f else 0f))
            } else { vx[i] = 0f; vz[i] = 0f; foam[i] = 0f }

            // gel et dégel
            if (t < -0.18f && w > 0f) {
                val m = min(w, -t * 0.16f * h); w -= m; ice[i] += m
            } else if (ice[i] > 0f) {
                val m = min(ice[i], (0.0012f + max(0f, t) * 0.35f) * h + (if (lava[i] > 0f) 0.05f else 0f)); ice[i] -= m; w += m
            }
            if (snow[i] > 0f) {
                anySnow = true
                var m = max(0f, t - 0.05f) * 0.45f * h
                if (w > 0.008f && ice[i] < 0.006f) m += 0.10f * h
                if (lava[i] > 0.005f) m += 1f
                if (m > 0f) { m = min(snow[i], m); snow[i] -= m; w += m * SNOW_WATER; wet[i] = min(1f, wet[i] + m * 14f) }
            }

            // lave : elle chauffe, l'eau la fait durcir en sifflant
            if (lava[i] > 0f) {
                var q = hot[i]
                if (w > 0f) {
                    val m = min(w, 0.55f * h); w -= m; vapor += m * cell; q -= h * 1.6f
                    if (rnd() < 0.05f) event(HISS, xOf(i), zOf(i))
                    if (q in 0.2f..0.23f) event(STONE, xOf(i), zOf(i))
                }
                q -= h * (0.045f + max(0f, -t) * 0.6f)
                if (q > 0.25f) temp[i] = max(t, 1.12f * q)
                if (q < 0.22f) { val m = min(lava[i], 0.5f * h); lava[i] -= m; rock[i] += m; stone[i] = min(1f, stone[i] + m * 60f); glass[i] *= 0.6f; if (lava[i] < 0.0005f) { rock[i] += lava[i]; lava[i] = 0f } }
                hot[i] = max(0f, q)
            } else if (hot[i] > 0f) hot[i] = max(0f, hot[i] - h * 0.12f)      // la roche neuve rougeoie encore

            // ébullition
            if (t > 0.42f && w > 0f && lava[i] <= 0f) {
                val m = min(w, (t - 0.3f) * 0.05f * h); w -= m; vapor += m * cell
                if (rnd() < 0.006f) event(STEAM, xOf(i), zOf(i))
            }

            // sable mouillé, qui sèche ; une flaque trop mince est bue
            if (w > 0.002f || ice[i] > 0.002f) {
                wet[i] += (1f - wet[i]) * 0.2f
                if (w < 0.012f && sand[i] > 0.02f) { val m = min(w, 0.012f * h); w -= m }
            } else {
                w = 0f
                if (wet[i] > 0f) wet[i] = max(0f, wet[i] - h * (0.006f + max(0f, t) * 0.35f))
            }
            if (i0 in 1 until nx - 1 && k in 1 until nz - 1) {
                val m = (wet[i - 1] + wet[i + 1] + wet[i - nx] + wet[i + nx]) * 0.25f
                if (m > wet[i]) wet[i] += (m - wet[i]) * 0.03f
            }

            // le sable très chauffé fond en verre
            if (t > 0.92f && sand[i] > 0f && w <= 0f) {
                bake[i] += h
                if (bake[i] > BAKE_S) {
                    val m = min(sand[i], 0.05f * h); sand[i] -= m; rock[i] += m
                    if (glass[i] < 0.5f && glass[i] + h > 0.5f) event(GLASS, xOf(i), zOf(i))
                    glass[i] = min(1f, glass[i] + h)
                }
            } else if (bake[i] > 0f) bake[i] = max(0f, bake[i] - h * 0.5f)

            // l'eau qui dépasse des parois déborde
            val over = rock[i] + sand[i] + lava[i] + w + ice[i] - BOX_H
            if (over > 0f) w = max(0f, w - over)
            if (w <= 0f && dc[i] + dm[i] + dy[i] > 0f) {
                // l'eau est partie : la couleur reste sur le sable
                val q = min(0.6f, (dc[i] + dm[i] + dy[i]) * 40f); val top = max(dc[i], max(dm[i], dy[i]))
                cr[i] += (1f - 0.85f * dc[i] / top - cr[i]) * q; cg[i] += (1f - 0.85f * dm[i] / top - cg[i]) * q; cb[i] += (1f - 0.85f * dy[i] / top - cb[i]) * q
                dc[i] = 0f; dm[i] = 0f; dy[i] = 0f
            }
            water[i] = w
            hold[i] = if (stone[i] + glass[i] > 0.4f) 9f else if (w > 0.015f) SUNK else { val q = wet[i]; rough[i] * (DRY + (DAMP - DRY) * q * q * (3f - 2f * q)) }
        }
    }

    // --- les couches derrière la vitre
    /** Colonne du bord [p] : devant (x), derrière (x), gauche (z), droite (z). */
    fun rimCell(p: Int): Int = when {
        p < nx -> (nz - 1) * nx + p
        p < 2 * nx -> p - nx
        p < 2 * nx + nz -> (p - 2 * nx) * nx
        else -> (p - 2 * nx - nz) * nx + nx - 1
    }
    private fun layers() {
        var changed = false
        for (p in 0 until rim) {
            val i = rimCell(p)
            val k = ((rock[i] + sand[i]) / LEVEL_H).toInt().coerceIn(0, LEVELS - 1)
            val last = rimTop[p]
            val r = byte(cr[i]); val g = byte(cg[i]); val b = byte(cb[i])
            for (l in (if (k > last) last + 1 else k)..k) {
                val o = (l * rim + p) * 4
                if (strata[o] != r || strata[o + 1] != g || strata[o + 2] != b) { strata[o] = r; strata[o + 1] = g; strata[o + 2] = b; strata[o + 3] = -1; changed = true }
            }
            rimTop[p] = k
        }
        if (changed) strataVersion++
    }
    /** Repart de la surface : tout ce qui est dessous prend la couleur donnée par [f] (colonne, hauteur -> 0xRRGGBB). */
    fun paintLayers(f: (Int, Float) -> Int) {
        for (p in 0 until rim) {
            val i = rimCell(p)
            rimTop[p] = ((rock[i] + sand[i]) / LEVEL_H).toInt().coerceIn(0, LEVELS - 1)
            for (l in 0 until LEVELS) { val c = f(i, (l + 0.5f) * LEVEL_H); val o = (l * rim + p) * 4; strata[o] = (c shr 16).toByte(); strata[o + 1] = (c shr 8).toByte(); strata[o + 2] = c.toByte(); strata[o + 3] = -1 }
        }
        strataVersion++
    }
    fun strataLoaded() {
        for (p in 0 until rim) { val i = rimCell(p); rimTop[p] = ((rock[i] + sand[i]) / LEVEL_H).toInt().coerceIn(0, LEVELS - 1) }
        strataVersion++
    }

    /** À rappeler quand les couches ont été remplies directement (boîte relue, annulation). */
    fun wake() {
        anyWater = true; anyLava = true; anyHeat = true; anyDye = true; anySnow = true
        for (i in 0 until n) { fx[i] = 0f; fz[i] = 0f; hold[i] = if (stone[i] + glass[i] > 0.4f) 9f else if (water[i] > 0.015f) SUNK else { val q = wet[i]; rough[i] * (DRY + (DAMP - DRY) * q * q * (3f - 2f * q)) } }
    }

    /** Vagues de fond : une poussée de l'eau autour de (x, z). */
    fun ripple(x: Float, z: Float, r: Float, push: Float) {
        spread(x, z, r, 1f) { i, _ ->
            if (water[i] > 0.01f) {
                val a = xOf(i) - x; val b = zOf(i) - z; val d = sqrt(a * a + b * b) + 0.01f
                fx[i] += a / d * push * water[i]; fz[i] += b / d * push * water[i]; foam[i] = min(1f, foam[i] + 0.25f)
            }
        }
    }

    // ------------------------------------------------------------------ mesures
    inline fun total(f: (Int) -> Float): Float { var s = 0.0; for (i in 0 until n) s += f(i); return (s * cell).toFloat() }
    inline fun share(f: (Int) -> Boolean): Float { var c = 0; for (i in 0 until n) if (f(i)) c++; return c / n.toFloat() }

    companion object {
        const val STEP = 1f / 60f
        /** Pentes tenues par le sable sec, mouillé, sous l'eau ; par la neige. */
        /** Écart de tenue d'un endroit à l'autre : de 0,8 à 1,2 fois la pente ordinaire. */
        const val ROUGHEST = 1.2f
        const val DRY = 0.60f; const val DAMP = 1.7f; const val SUNK = 0.42f; const val SNOW_HOLD = 1.0f
        const val SKIN = 0.012f
        const val GRAVITY = 5f
        /** Au-delà de cette profondeur l'onde ne va plus plus vite : le calcul reste stable. */
        const val DEEP = 0.45f
        /** Eau contenue dans la neige. */
        const val SNOW_WATER = 0.5f
        /** Secondes de grand feu avant que le sable ne devienne du verre. */
        const val BAKE_S = 3.2f
        const val LEVELS = 48
        const val LEVEL_H = 1f / LEVELS
        private const val SQRT2 = 1.41421f
        // évènements
        const val CRACK = 1; const val HISS = 2; const val STONE = 3; const val STEAM = 4; const val GLASS = 5
        const val BLOOM = 6; const val HOP = 7; const val SPLASH = 8; const val PETALS = 9; const val PLOP = 10; const val RAIN = 11; const val LILY = 12; const val DOUSE = 13; const val IGNITE = 14
        fun byte(v: Float): Byte = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
    }
}
