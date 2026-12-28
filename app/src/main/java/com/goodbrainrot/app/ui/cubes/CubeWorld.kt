package com.goodbrainrot.app.ui.cubes

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Cubidou » — le monde : une petite île de cubes, ce qu'on y pose, l'eau qui coule, où l'on peut marcher.
// Du calcul pur, sans Android (voir CubeWorldTest).
//
// Repère : la case (x, y, z) occupe un cube de côté 1 ; le dessus de la pelouse est à la hauteur 0 et le milieu de l'île à
// l'origine (voir [CubeWorld.OX], [CubeWorld.OY]).
// ===========================================================================

/**
 * Tout ce qu'une case peut contenir. [code] est enregistré : ne jamais le changer. [full] : un cube plein ; [soft] : posé au
 * sol (arbre, fleur, lampe…), il descend tout seul jusqu'à ce qui le porte ; [tint] : couleur du cube laqué.
 */
internal enum class Cube(val code: Int, val full: Boolean = false, val soft: Boolean = false, val tint: Int = 0xFFFFFF) {
    AIR(0),
    GRASS(1, true), EARTH(2, true), ROCK(3, true), SAND(4, true), SNOW(5, true),
    RED(10, true, tint = 0xF2434F), ORANGE(11, true, tint = 0xFF9130), YELLOW(12, true, tint = 0xFFCB2B), GREEN(13, true, tint = 0x4CC45C), BLUE(14, true, tint = 0x3B9BF5),
    PURPLE(15, true, tint = 0xA274F0), PINK(16, true, tint = 0xFF86B7), WHITE(17, true, tint = 0xFFF7EA), MINT(18, true, tint = 0x8FE3CC),
    STONE(20, true), WOOD(21, true), BRICK(22, true), ROOF(23), GLASS(24, true),
    DOOR(30, soft = true), FENCE(31, soft = true), LAMP(32, soft = true), TREE(33, soft = true), FIR(34, soft = true), FLOWER(35, soft = true), WATER(36);

    /** On peut se tenir dessus (et rien ne passe à travers). */
    val solid get() = full || this == ROOF
    /** Couleur unie, celle que les tout-petits connaissent déjà. */
    val plain get() = code in 10..19

    companion object {
        /** Une porte tournée s'enregistre [TURNED] + son nombre de quarts de tour (0..3) ; 30 : une porte d'avant, qui suit ses murs. */
        const val TURNED = 40
        private val BY = arrayOfNulls<Cube>(64).also { a -> for (k in entries) a[k.code] = k; for (q in 0..3) a[TURNED + q] = DOOR }
        fun of(code: Int): Cube = BY.getOrNull(code) ?: AIR
    }
}

/** Le pays où l'on construit : ce qui couvre l'île, et ses habitants. [key] est enregistré. */
internal enum class Land(val key: String, val top: Cube) { MEADOW("meadow", Cube.GRASS), BEACH("beach", Cube.SAND), SNOW("snow", Cube.SNOW), PLAN("plan", Cube.GRASS) }

internal class CubeWorld(val land: Land) {
    companion object {
        const val N = 20; const val H = 18
        /** Couche de la pelouse ; en dessous de [HARD], l'île ne se creuse pas (elle garde toujours son fond). */
        const val GROUND = 4; const val HARD = 3
        const val OX = -N / 2; const val OY = -GROUND - 1
        const val CELLS = N * N * H
        fun ix(x: Int, y: Int, z: Int) = (y * N + z) * N + x
        fun x(i: Int) = i % N
        fun z(i: Int) = i / N % N
        fun y(i: Int) = i / (N * N)
        fun inside(x: Int, y: Int, z: Int) = x in 0 until N && z in 0 until N && y in 0 until H
        /** Directions : +x, -x, +y, -y, +z, -z. */
        val DX = intArrayOf(1, -1, 0, 0, 0, 0); val DY = intArrayOf(0, 0, 1, -1, 0, 0); val DZ = intArrayOf(0, 0, 0, 0, 1, -1)
        private val AROUND = intArrayOf(0, 1, 4, 5)

        fun hash(x: Int, y: Int, z: Int): Float { var h = x * 374761393 + y * 668265263 + z * 1442695041; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
        /** Bord de l'île dans la direction [a]. */
        fun rim(a: Float, small: Boolean) = if (small) 6.1f + 0.25f * sin(3f * a + 1f) else 9.0f + 0.42f * sin(3f * a + 1f) + 0.3f * sin(5f * a + 2f)

        /** Relit un monde enregistré ; null si ce n'en est pas un. */
        fun decode(land: Land, s: String): CubeWorld? {
            val w = CubeWorld(land); var i = 0
            for (run in s.split(",")) {
                val p = run.split("x"); val code = p[0].toIntOrNull() ?: return null; val n = if (p.size > 1) p[1].toIntOrNull() ?: return null else 1
                if (n < 1 || n > CELLS - i) return null
                java.util.Arrays.fill(w.c, i, i + n, if (Cube.of(code) == Cube.AIR) 0 else code.toByte()); i += n
            }
            return if (i == CELLS) w else null
        }
    }

    val c = ByteArray(CELLS)
    fun at(x: Int, y: Int, z: Int): Cube = if (inside(x, y, z)) Cube.of(c[ix(x, y, z)].toInt()) else Cube.AIR
    fun at(i: Int): Cube = Cube.of(c[i].toInt())
    fun set(x: Int, y: Int, z: Int, k: Cube) { if (inside(x, y, z)) c[ix(x, y, z)] = k.code.toByte() }

    /** Un cube de toit n'est entier que sous un autre : seul, il prend la forme d'un toit. */
    fun roofFull(x: Int, y: Int, z: Int) = at(x, y + 1, z).let { it.solid || it == Cube.LAMP || it == Cube.FENCE || it == Cube.DOOR }
    /** Cache la face du voisin. */
    fun hides(x: Int, y: Int, z: Int): Boolean { val k = at(x, y, z); return (k.full && k != Cube.GLASS) || (k == Cube.ROOF && roofFull(x, y, z)) }
    /** Un toit continue de ce côté. */
    fun roofOn(x: Int, y: Int, z: Int) = at(x, y, z).solid

    /** Hauteur (0..1) d'un toit au point (a, b) de sa case ; un toit tout seul est un chapeau de tour. */
    fun roofHeight(x: Int, y: Int, z: Int, a: Float, b: Float): Float {
        val px = roofOn(x + 1, y, z); val mx = roofOn(x - 1, y, z); val pz = roofOn(x, y, z + 1); val mz = roofOn(x, y, z - 1)
        if (!px && !mx && !pz && !mz) { val e = min(min(a, 1f - a), min(b, 1f - b)).coerceAtLeast(0f) * 2f; return 1.45f * (0.72f * e + 0.28f * e * e) }
        val hx = min(if (mx) 1f else a, if (px) 1f else 1f - a); val hz = min(if (mz) 1f else b, if (pz) 1f else 1f - b)
        var h = min(hx, hz)
        // (à l'intérieur d'un angle : les deux pentes voisines se rejoignent en creux)
        if (px && pz && !roofOn(x + 1, y, z + 1)) h = min(h, max(1f - a, 1f - b)); if (mx && pz && !roofOn(x - 1, y, z + 1)) h = min(h, max(a, 1f - b))
        if (px && mz && !roofOn(x + 1, y, z - 1)) h = min(h, max(1f - a, b)); if (mx && mz && !roofOn(x - 1, y, z - 1)) h = min(h, max(a, b))
        return h.coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------------ poser, enlever, annuler
    /** Des cases changées d'un seul geste. */
    class Edit(val at: IntArray, val was: ByteArray, val now: ByteArray)
    private val done = ArrayList<Edit>(); private val undone = ArrayList<Edit>()
    val canUndo get() = done.isNotEmpty(); val canRedo get() = undone.isNotEmpty()
    /** Augmente à chaque changement : ce qui en dépend (eau, lumière, maillages) se refait. */
    var version = 0; private set

    private fun commit(change: LinkedHashMap<Int, Byte>): Edit? {
        val keep = change.entries.filter { c[it.key] != it.value }; if (keep.isEmpty()) return null
        val e = Edit(IntArray(keep.size) { keep[it].key }, ByteArray(keep.size) { c[keep[it].key] }, ByteArray(keep.size) { keep[it].value })
        for (i in e.at.indices) c[e.at[i]] = e.now[i]
        done.add(e); if (done.size > 500) done.removeAt(0); undone.clear(); version++
        return e
    }
    fun undo(): Edit? { val e = done.removeLastOrNull() ?: return null; for (i in e.at.indices) c[e.at[i]] = e.was[i]; undone.add(e); version++; return Edit(e.at, e.now, e.was) }
    fun redo(): Edit? { val e = undone.removeLastOrNull() ?: return null; for (i in e.at.indices) c[e.at[i]] = e.now[i]; done.add(e); version++; return e }
    fun forgetHistory() { done.clear(); undone.clear() }
    fun touch() { version++ }

    /** Où se poserait [k] visé en (x, y, z) : lui-même, ou plus bas pour ce qui a besoin d'un sol ; -1 si c'est impossible. */
    fun landing(k: Cube, x: Int, y: Int, z: Int): Int {
        if (!inside(x, y, z)) return -1
        var h = y; if (k.soft) { while (h > 0 && at(x, h - 1, z).let { !it.solid }) { if (at(x, h - 1, z) != Cube.AIR && at(x, h - 1, z) != Cube.WATER) break; h-- }; if (h == 0) h = y }
        val was = at(x, h, z); return if (was == Cube.AIR || was == Cube.FLOWER || was == Cube.WATER) ix(x, h, z) else -1
    }

    /** [turn] : quarts de tour d'une porte ; -1 : elle suit ses murs. */
    fun place(k: Cube, x: Int, y: Int, z: Int, turn: Int = -1): Edit? {
        val i = landing(k, x, y, z); if (i < 0) return null
        return commit(linkedMapOf(i to raw(k, turn)))
    }
    private fun raw(k: Cube, turn: Int): Byte = (if (k == Cube.DOOR && turn >= 0) Cube.TURNED + turn % 4 else k.code).toByte()

    // ------------------------------------------------------------------ le sens des portes
    /** Quarts de tour de la porte [i] : 0, elle barre le chemin vers z ; 1, vers x ; 2 et 3, les mêmes, qui s'ouvrent de l'autre côté. */
    fun turnOf(i: Int): Int {
        val v = c[i].toInt(); if (v >= Cube.TURNED) return v - Cube.TURNED
        val x = x(i); val y = y(i); val z = z(i)
        return if ((at(x + 1, y, z).solid || at(x - 1, y, z).solid) || !(at(x, y, z + 1).solid || at(x, y, z - 1).solid)) 0 else 1
    }
    /** Le sens d'une porte qu'on pose : dans l'alignement de ses murs ; sans mur, ou dans un angle, face à celui qui regarde ([ex], [ez] : vers lui). */
    fun facing(x: Int, y: Int, z: Int, ex: Float, ez: Float): Int {
        fun wall(a: Int, b: Int) = if (at(a, y, b).let { it.solid || it == Cube.DOOR }) 1 else 0
        val along = wall(x + 1, z) + wall(x - 1, z); val across = wall(x, z + 1) + wall(x, z - 1)
        return if (along > across) 0 else if (across > along) 1 else if (abs(ez) >= abs(ex)) 0 else 1
    }
    /** Tourne la porte [i] d'un quart de tour. */
    fun turn(i: Int): Edit? = if (at(i) != Cube.DOOR) null else commit(linkedMapOf(i to raw(Cube.DOOR, turnOf(i) + 1)))
    /** Met [k] à la place de ce qui est là (une porte dans un mur, une autre couleur). */
    fun swap(k: Cube, x: Int, y: Int, z: Int, turn: Int = -1): Edit? = if (!inside(x, y, z) || y < HARD) null else commit(linkedMapOf(ix(x, y, z) to raw(k, turn)))

    /** Enlève une case ; ce qui poussait ou tenait dessus descend d'autant. */
    fun remove(x: Int, y: Int, z: Int): Edit? {
        if (!inside(x, y, z) || y < HARD || at(x, y, z) == Cube.AIR) return null
        val ch = LinkedHashMap<Int, Byte>(); ch[ix(x, y, z)] = 0
        fun now(h: Int) = Cube.of((ch[ix(x, h, z)] ?: c[ix(x, h, z)]).toInt())
        var h = y + 1
        while (h < H && at(x, h, z).soft) {
            var d = h; while (d > 0 && now(d - 1) == Cube.AIR) d--
            if (d == 0) break                                     // (rien dessous : il flotte, on est sur une île volante)
            ch[ix(x, h, z)] = 0; ch[ix(x, d, z)] = c[ix(x, h, z)]; h++
        }
        return commit(ch)
    }

    // ------------------------------------------------------------------ enregistrement
    fun encode(): String {
        val s = StringBuilder(); var i = 0
        while (i < CELLS) { var n = 1; while (i + n < CELLS && c[i + n] == c[i]) n++; if (s.isNotEmpty()) s.append(','); s.append(c[i].toInt()); if (n > 1) s.append('x').append(n); i += n }
        return s.toString()
    }

    // ------------------------------------------------------------------ l'eau
    /**
     * L'eau du monde : chaque source coule, tombe, s'étale un peu là où elle touche le sol, et quitte l'île en cascade.
     * [depth] : 0 = sec, sinon hauteur d'eau de la case ; [step] : à combien de pas de sa source elle arrive (pour la voir couler).
     */
    class Water {
        val depth = FloatArray(CELLS); val fall = BooleanArray(CELLS); val step = ShortArray(CELLS); val src = IntArray(CELLS)
        /** Colonnes (z * N + x) où l'eau quitte l'île par le bas. */
        val void = LinkedHashSet<Int>()
        fun wet(x: Int, y: Int, z: Int) = inside(x, y, z) && depth[ix(x, y, z)] > 0f
    }

    fun flow(out: Water): Water {
        out.depth.fill(0f); out.fall.fill(false); out.step.fill(0); out.void.clear()
        val far = IntArray(CELLS) { 99 }; val q = ArrayDeque<Int>()
        for (i in 0 until CELLS) if (c[i].toInt() == Cube.WATER.code) { far[i] = 0; out.src[i] = i; out.depth[i] = LEVEL; q.addLast(i) }
        fun open(x: Int, y: Int, z: Int) = inside(x, y, z) && at(x, y, z).let { it == Cube.AIR || it == Cube.FENCE || it == Cube.WATER }
        while (q.isNotEmpty()) {
            val i = q.removeFirst(); val x = x(i); val y = y(i); val z = z(i); val d = far[i]; val st = out.step[i] + 1
            fun wet(j: Int, dist: Int, falling: Boolean) {
                if (dist >= far[j]) return
                if (out.depth[j] == 0f) { out.step[j] = min(st, 250).toShort(); out.src[j] = out.src[i] }
                far[j] = dist; if (falling) out.fall[j] = true
                out.depth[j] = if (out.fall[j]) 1f else LEVEL - 0.12f * dist; q.addLast(j)
            }
            if (y == 0) { out.void.add(z * N + x); continue }
            if (open(x, y - 1, z)) { if (at(x, y - 1, z) != Cube.WATER) wet(ix(x, y - 1, z), 0, true); continue }
            // un bord tout près : elle y va, au lieu de s'étaler ; dans une rigole, elle court jusqu'au bout
            var ways = 0; for (k in AROUND) if (open(x + DX[k], y, z + DZ[k])) ways++
            val next = if (ways <= 2) d else d + 1; if (next > SPREAD) continue
            var drop = false; for (k in AROUND) { val a = x + DX[k]; val b = z + DZ[k]; if ((open(a, y, b) || !inside(a, y, b)) && !at(a, y - 1, b).solid) drop = true }
            for (k in AROUND) {
                val a = x + DX[k]; val b = z + DZ[k]; if (!open(a, y, b)) continue
                if (drop && at(a, y - 1, b).solid) continue
                wet(ix(a, y, b), next, false)
            }
        }
        return out
    }
    private val LEVEL = 0.86f; private val SPREAD = 3

    // ------------------------------------------------------------------ viser
    /** Ce que le doigt touche : la case, la face (voir [DX]), ou rien ([i] = -1). */
    class Hit { var i = -1; var face = 2; var t = 0f; var px = 0f; var py = 0f; var pz = 0f }

    /** Un rayon à travers le monde, depuis (ox, oy, oz), dans la direction d. [ghost] : cases qui comptent comme pleines. */
    fun ray(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, out: Hit, water: Water? = null, ghost: Set<Int>? = null): Boolean {
        out.i = -1
        val x0 = ox - OX; val y0 = oy - OY; val z0 = oz - OX
        // entrée dans la boîte du monde
        var t0 = 0f; var t1 = 200f; var face = 2
        fun slab(o: Float, d: Float, hi: Float, f: Int) {
            if (abs(d) < 1e-6f) { if (o < 0f || o > hi) t1 = -1f; return }
            var a = -o / d; var b = (hi - o) / d; if (a > b) { val s = a; a = b; b = s }
            if (a > t0) { t0 = a; face = if (d > 0f) f + 1 else f }; if (b < t1) t1 = b
        }
        slab(x0, dx, N.toFloat(), 0); slab(y0, dy, H.toFloat(), 2); slab(z0, dz, N.toFloat(), 4)
        if (t0 > t1) return false
        var x = floor(x0 + dx * (t0 + 1e-4f)).toInt().coerceIn(0, N - 1); var y = floor(y0 + dy * (t0 + 1e-4f)).toInt().coerceIn(0, H - 1); var z = floor(z0 + dz * (t0 + 1e-4f)).toInt().coerceIn(0, N - 1)
        val sx = if (dx > 0f) 1 else -1; val sy = if (dy > 0f) 1 else -1; val sz = if (dz > 0f) 1 else -1
        fun next(o: Float, d: Float, c: Int) = if (abs(d) < 1e-6f) 1e9f else ((if (d > 0f) c + 1f else c.toFloat()) - o) / d
        var tx = next(x0, dx, x); var ty = next(y0, dy, y); var tz = next(z0, dz, z); var t = t0
        while (true) {
            val i = ix(x, y, z); val k = at(i); val tEnd = min(tx, min(ty, tz))
            var hit = -1f; var hf = face
            if (k.solid || k == Cube.WATER || ghost?.contains(i) == true) {
                if (k == Cube.ROOF && !roofFull(x, y, z)) {
                    // le long de la pente
                    var s = t; while (s <= tEnd) { val a = x0 + dx * s - x; val b = z0 + dz * s - z; if (y0 + dy * s - y <= roofHeight(x, y, z, a.coerceIn(0f, 1f), b.coerceIn(0f, 1f)) + 0.04f) { hit = s; if (s > t + 0.03f) hf = 2; break }; s += 0.04f }
                } else hit = t
            } else if (k == Cube.DOOR || k == Cube.FENCE) hit = t
            else if (k == Cube.FLOWER || k == Cube.LAMP) { val top = if (k == Cube.FLOWER) 0.6f else 0.9f; var s = t; while (s <= tEnd) { val a = x0 + dx * s - x - 0.5f; val b = z0 + dz * s - z - 0.5f; if (y0 + dy * s - y <= top && a * a + b * b < 0.16f) { hit = s; break }; s += 0.05f } }
            else if (k == Cube.TREE || k == Cube.FIR) hit = ball(x0, y0, z0, dx, dy, dz, x + 0.5f, y + 0.5f, z + 0.5f, 0.45f, t, tEnd)
            if (hit < 0f && k == Cube.AIR && y > 0) {
                // le feuillage d'un arbre dépasse sur les cases du dessus
                val under = at(x, y - 1, z)
                if (under == Cube.TREE || under == Cube.FIR) { hit = ball(x0, y0, z0, dx, dy, dz, x + 0.5f, y + 0.35f, z + 0.5f, 0.72f, t, tEnd); if (hit >= 0f) { fill(out, ix(x, y - 1, z), face, hit, ox, oy, oz, dx, dy, dz); return true } }
            }
            if (hit < 0f && water != null && water.depth[i] > 0f) { hit = t }
            if (hit >= 0f) { fill(out, i, hf, hit, ox, oy, oz, dx, dy, dz); return true }
            t = tEnd
            if (tx <= ty && tx <= tz) { x += sx; face = if (sx > 0) 1 else 0; tx += abs(1f / dx) } else if (ty <= tz) { y += sy; face = if (sy > 0) 3 else 2; ty += abs(1f / dy) } else { z += sz; face = if (sz > 0) 5 else 4; tz += abs(1f / dz) }
            if (!inside(x, y, z)) return false
        }
    }
    private fun fill(h: Hit, i: Int, f: Int, t: Float, ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float) { h.i = i; h.face = f; h.t = t; h.px = ox + dx * t; h.py = oy + dy * t; h.pz = oz + dz * t }
    private fun ball(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, cx: Float, cy: Float, cz: Float, r: Float, a: Float, b: Float): Float {
        val x = cx - ox; val y = cy - oy; val z = cz - oz; val m = x * dx + y * dy + z * dz; val d2 = x * x + y * y + z * z - m * m; if (d2 > r * r) return -1f
        val t = m - sqrt(r * r - d2); return if (t in a - 0.02f..b + 0.02f) t else -1f
    }

    // ------------------------------------------------------------------ marcher
    fun free(x: Int, y: Int, z: Int) = inside(x, y, z) && at(x, y, z).let { it == Cube.AIR || it == Cube.FLOWER || it == Cube.DOOR || it == Cube.WATER }
    /** Peut-on se tenir dans cette case ? */
    fun stand(x: Int, y: Int, z: Int) = y > 0 && free(x, y, z) && at(x, y - 1, z).solid
    /** Hauteur des pieds au point (px, pz) de la case de hauteur [y]. */
    fun floorAt(px: Float, y: Int, pz: Float): Float {
        val x = floor(px - OX).toInt(); val z = floor(pz - OX).toInt()
        if (at(x, y - 1, z) == Cube.ROOF && !roofFull(x, y - 1, z)) return OY + y - 1f + min(1f, roofHeight(x, y - 1, z, px - OX - x, pz - OX - z))
        return (OY + y).toFloat()
    }
    /** La première case où se tenir en descendant depuis (x, y, z), ou -1. */
    fun drop(x: Int, y: Int, z: Int): Int { var h = y; while (h > 0 && free(x, h, z)) { if (stand(x, h, z)) return ix(x, h, z); h-- }; return -1 }

    /**
     * Le chemin de [from] vers [goal] (cases où se tenir) : on monte une marche à la fois, on saute de n'importe quelle
     * hauteur, on passe les portes. Si [goal] est hors d'atteinte, on s'en approche le plus possible. [from] n'y est pas.
     */
    fun path(from: Int, goal: Int): IntArray {
        val prev = IntArray(CELLS) { -1 }; val q = ArrayDeque<Int>(); prev[from] = from; q.addLast(from)
        val gx = x(goal); val gy = y(goal); val gz = z(goal); var best = from; var bd = Float.MAX_VALUE
        while (q.isNotEmpty()) {
            val i = q.removeFirst(); val x = x(i); val y = y(i); val z = z(i)
            val d = ((x - gx) * (x - gx) + (z - gz) * (z - gz)).toFloat() + 1.5f * (y - gy) * (y - gy); if (d < bd) { bd = d; best = i }
            if (i == goal) break
            for (k in AROUND) {
                val a = x + DX[k]; val b = z + DZ[k]; if (!inside(a, y, b)) continue
                val to = if (stand(a, y, b)) ix(a, y, b) else if (!free(a, y, b)) { if (y + 1 < H && stand(a, y + 1, b) && free(x, y + 1, z)) ix(a, y + 1, b) else -1 } else drop(a, y, b)
                if (to >= 0 && prev[to] < 0) { prev[to] = i; q.addLast(to) }
            }
            for (k in 0..3) { val sx = if (k < 2) 1 else -1; val sz = if (k % 2 == 0) 1 else -1
                if (stand(x + sx, y, z + sz) && stand(x + sx, y, z) && stand(x, y, z + sz) && at(x + sx, y, z) != Cube.DOOR && at(x, y, z + sz) != Cube.DOOR && at(x, y, z) != Cube.DOOR && at(x + sx, y, z + sz) != Cube.DOOR) { val to = ix(x + sx, y, z + sz); if (prev[to] < 0) { prev[to] = i; q.addLast(to) } } }
        }
        val out = ArrayList<Int>(); var i = best; while (i != from) { out.add(i); i = prev[i] }
        return IntArray(out.size) { out[out.size - 1 - it] }
    }
    /** Une case où se tenir près de (x, z), en partant du haut. */
    fun near(x: Int, z: Int): Int {
        for (r in 0..N) for (a in -r..r) for (b in -r..r) {
            if (max(abs(a), abs(b)) != r || !inside(x + a, 0, z + b)) continue
            for (h in GROUND + 1 until H) if (stand(x + a, h, z + b) && at(x + a, h, z + b) != Cube.WATER) return ix(x + a, h, z + b)
        }
        return -1
    }

    // ------------------------------------------------------------------ la terre et les mondes de départ
    private fun island(small: Boolean) {
        for (z in 0 until N) for (x in 0 until N) {
            val dx = x + 0.5f - N / 2f; val dz = z + 0.5f - N / 2f; val d = sqrt(dx * dx + dz * dz); val r = rim(atan2(dz, dx), small); val j = (hash(x, 7, z) - 0.5f) * (if (small) 0.25f else 0.7f)
            if (d < r) set(x, GROUND, z, land.top)
            if (d < r - 0.35f) set(x, 3, z, if (land == Land.BEACH) Cube.SAND else Cube.EARTH)
            if (d < r * 0.84f + j * 1.1f) set(x, 2, z, Cube.EARTH)
            if (d < r * 0.62f + j * 1.6f) set(x, 1, z, Cube.ROCK)
            if (d < r * 0.36f + j * 1.6f) set(x, 0, z, Cube.ROCK)
        }
    }
    private fun box(x0: Int, y0: Int, z0: Int, x1: Int, y1: Int, z1: Int, k: Cube) { for (y in y0..y1) for (z in z0..z1) for (x in x0..x1) set(x, y, z, k) }
    /** Une maison creuse : murs, porte devant (+z), fenêtres, toit à quatre pentes. */
    private fun house(x: Int, z: Int, w: Int, d: Int, h: Int, wall: Cube, door: Int) {
        val g = GROUND + 1
        box(x, g, z, x + w - 1, g + h - 1, z + d - 1, wall); box(x + 1, g, z + 1, x + w - 2, g + h - 1, z + d - 2, Cube.AIR)
        set(x + door, g, z + d - 1, Cube.DOOR); set(x + w - 1, g + (if (h > 1) 1 else 0), z + d / 2, Cube.GLASS); set(x + (if (door > 1) 1 else w - 2), g + 1, z + d - 1, Cube.GLASS)
        var k = 0; while (w - 2 * k > 0 && d - 2 * k > 0) { box(x + k, g + h + k, z + k, x + w - 1 - k, g + h + k, z + d - 1 - k, Cube.ROOF); k++ }
        set(x + 1, g, z + 1, Cube.LAMP)
    }

    /** L'île de départ : jamais vide, avec déjà un peu de vie à changer. */
    fun start(): CubeWorld {
        c.fill(0); island(land == Land.PLAN); val g = GROUND + 1
        when (land) {
            Land.MEADOW -> {
                house(4, 7, 4, 4, 2, Cube.MINT, 2)
                // la falaise, sa source, le bassin et le ruisseau qui quitte l'île
                box(12, g, 3, 15, g + 1, 5, Cube.STONE); box(12, g + 2, 3, 15, g + 2, 4, Cube.STONE); set(12, g + 1, 5, Cube.GRASS); set(15, g + 1, 5, Cube.GRASS); set(12, g + 3, 3, Cube.FIR); set(15, g + 3, 4, Cube.FLOWER)
                box(13, g + 1, 5, 14, g + 1, 5, Cube.AIR); set(13, g + 2, 4, Cube.WATER); set(14, g + 2, 4, Cube.WATER); box(13, g + 3, 3, 14, g + 3, 3, Cube.STONE)
                box(12, GROUND, 6, 15, GROUND, 8, Cube.AIR); box(16, GROUND, 7, 19, GROUND, 7, Cube.AIR); set(12, GROUND, 6, Cube.GRASS); set(12, GROUND, 8, Cube.GRASS)
                // une petite tour de couleurs
                box(13, g, 13, 14, g + 1, 14, Cube.RED); box(13, g + 2, 13, 14, g + 2, 14, Cube.YELLOW); box(13, g + 3, 13, 14, g + 3, 14, Cube.ROOF); set(12, g, 14, Cube.BLUE); set(12, g + 1, 14, Cube.ROOF)
                for ((x, z) in listOf(3 to 5, 9 to 3, 16 to 11, 3 to 13)) set(x, g, z, Cube.TREE); set(7, g, 3, Cube.FIR); set(5, g, 4, Cube.FIR)
                for ((x, z) in listOf(8 to 11, 4 to 12, 9 to 8, 11 to 9, 7 to 14, 15 to 16, 11 to 5)) set(x, g, z, Cube.FLOWER)
                for (x in 7..10) set(x, g, 16, Cube.FENCE); set(11, g, 16, Cube.LAMP)
            }
            Land.BEACH -> {
                // un lagon, un château de sable, un ponton
                for (z in 0 until N) for (x in 0 until N) { val a = x + 0.5f - 13f; val b = z + 0.5f - 12.5f; if (a * a / 9.5f + b * b / 7f < 1f) set(x, GROUND, z, Cube.AIR) }
                set(12, GROUND, 12, Cube.WATER); set(14, GROUND, 13, Cube.WATER); set(13, GROUND, 11, Cube.WATER)
                box(4, g, 5, 8, g + 1, 9, Cube.SAND); box(5, g, 6, 7, g + 1, 8, Cube.AIR); set(6, g, 9, Cube.DOOR); set(6, g + 1, 9, Cube.SAND)
                for ((x, z) in listOf(4 to 5, 8 to 5, 4 to 9, 8 to 9)) { set(x, g + 2, z, Cube.SAND); set(x, g + 3, z, Cube.ROOF) }; set(6, g + 2, 5, Cube.SAND); set(4, g + 2, 7, Cube.SAND); set(8, g + 2, 7, Cube.SAND)
                for (z in 13..16) set(10, GROUND, z, Cube.WOOD); set(10, g, 16, Cube.LAMP)
                for ((x, z) in listOf(3 to 11, 11 to 4, 16 to 9, 12 to 16)) set(x, g, z, Cube.TREE); for ((x, z) in listOf(9 to 3, 5 to 13, 16 to 7)) set(x, g, z, Cube.FLOWER)
                set(14, g, 5, Cube.BLUE); set(15, g, 5, Cube.YELLOW); set(14, g, 6, Cube.RED); set(14, g + 1, 5, Cube.PINK)
            }
            Land.SNOW -> {
                // un igloo, un chalet, une forêt de sapins
                box(11, g, 5, 15, g, 9, Cube.WHITE); box(12, g, 6, 14, g, 8, Cube.AIR); box(11, g + 1, 6, 15, g + 1, 8, Cube.WHITE); box(12, g + 1, 5, 14, g + 1, 9, Cube.WHITE); box(12, g + 1, 6, 14, g + 1, 8, Cube.AIR); box(12, g + 2, 6, 14, g + 2, 8, Cube.WHITE)
                set(11, g, 5, Cube.AIR); set(15, g, 5, Cube.AIR); set(11, g, 9, Cube.AIR); set(15, g, 9, Cube.AIR); set(13, g, 9, Cube.DOOR); set(13, g, 6, Cube.LAMP)
                house(4, 10, 4, 4, 2, Cube.WOOD, 2)
                for ((x, z) in listOf(3 to 6, 5 to 5, 7 to 4, 9 to 3, 6 to 7, 16 to 12, 14 to 15, 3 to 8)) set(x, g, z, Cube.FIR)
                box(10, GROUND, 12, 12, GROUND, 13, Cube.AIR); set(11, GROUND, 12, Cube.WATER); set(9, g, 14, Cube.LAMP); set(13, g, 12, Cube.FENCE); set(13, g, 13, Cube.FENCE)
                set(9, g, 8, Cube.RED); set(9, g, 9, Cube.GREEN); set(9, g + 1, 8, Cube.WHITE)
            }
            Land.PLAN -> for ((x, z) in listOf(5 to 6, 14 to 6)) set(x, g, z, Cube.TREE)
        }
        forgetHistory(); version++
        return this
    }
}
