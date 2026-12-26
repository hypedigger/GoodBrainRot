package com.goodbrainrot.app.ui.bubbles

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Les mains en l'air : ce qui bouge devant la caméra, en comparant l'image à celles d'avant (aucun modèle, rien n'est gardé
 * plus d'une demi-seconde). Pur calcul : l'image arrive déjà réduite à une petite grille, droite et en miroir ([w] × [h]
 * cases ; clarté et deux teintes, de 0 à 255).
 *
 * Une case « bouge » si elle diffère à la fois de l'image d'il y a un instant et de celle d'encore avant : ainsi la place que la
 * main vient de quitter ne compte pas. Le seuil suit le bruit de l'image (une pièce sombre grésille). Ne comptent pas non plus :
 * tout ce qui bouge quand l'image entière bouge (téléphone bousculé, lampe allumée), une grande silhouette lente (un
 * parent qui passe derrière), ce qui remue sans arrêt au même endroit (télévision, ventilateur), et les lignes trop fines
 * (le bord du corps qui respire).
 */
internal class HandMotion(val w: Int, val h: Int) {
    companion object {
        private const val RING = 24
        /** Retards (ms) des deux paires d'images comparées : gestes vifs, gestes lents. */
        private val BACK = intArrayOf(66, 133, 330, 660)
        private const val MIN_Y = 2.6f; private const val MIN_C = 2.4f
        /** Silence après une secousse, une lampe allumée… (ms). */
        const val HOLD_MS = 380L
        /** Part du temps où une case peut bouger avant de n'être plus qu'un remuement ordinaire. */
        private const val BUSY = 0.36f
        const val CALM = 0; const val SHAKEN = 1; const val WARMING = 2
    }

    private val n = w * h; private val long = max(w, h)
    private val yy = Array(RING) { FloatArray(n) }; private val uu = Array(RING) { FloatArray(n) }; private val vv = Array(RING) { FloatArray(n) }
    private val at = LongArray(RING); private var head = -1; private var filled = 0
    private val noise = FloatArray(n); private val noiseC = FloatArray(n); private var quiet = 0
    private val score = FloatArray(n); private val pair = FloatArray(n); private val solid = BooleanArray(n); private val busy = FloatArray(n)
    private val tmp = FloatArray(n)
    private val label = IntArray(n); private val stack = IntArray(n)
    private var calmFrom = 0L; private var last = 0L

    /** Cases où une main bouge en ce moment (0 ou 1), et la même chose qui s'efface en douceur, pour le dessin. */
    val hands = FloatArray(n); val glow = FloatArray(n)
    /** CALM : on joue ; SHAKEN : l'image entière bouge ; WARMING : pas encore assez d'images. */
    var state = WARMING; private set
    /** Une silhouette passe derrière (pour les essais). */
    var passer = false; private set
    var shakes = 0; private set

    fun reset() { head = -1; filled = 0; quiet = 0; state = WARMING; hands.fill(0f); glow.fill(0f); busy.fill(0f); people.clear() }

    /** Le téléphone lui-même a senti un choc (accéléromètre). */
    fun nudged(tMs: Long) { shake(tMs) }
    private fun shake(t: Long) { if (state != SHAKEN) shakes++; state = SHAKEN; calmFrom = t + HOLD_MS; hands.fill(0f); people.clear() }

    private fun older(t: Long, ms: Int): Int {
        var best = -1; var bd = Long.MAX_VALUE
        for (k in 1 until filled) { val i = (head - k + RING) % RING; val d = abs(t - at[i] - ms); if (d < bd) { bd = d; best = i } }
        return if (best >= 0 && bd <= max(40, ms * 45 / 100)) best else -1
    }

    /** Clarté d'ensemble de [a] par rapport à [b], sans se laisser tromper par ce qui bouge. */
    private fun gain(a: FloatArray, b: FloatArray): Float {
        var sa = 0f; var sb = 0f; for (i in 0 until n) { sa += a[i]; sb += b[i] }
        var g = if (sb > 1f) sa / sb else 1f
        repeat(2) { var p = 0f; var q = 0f; for (i in 0 until n) { val r = (a[i] - g * b[i]) / 5f; val k = 1f / (1f + r * r); p += k * k * a[i] * b[i]; q += k * k * b[i] * b[i] }; if (q > 1f) g = p / q }
        return g.coerceIn(0.5f, 2f)
    }
    private fun median(a: FloatArray): Float { var lo = 0f; var hi = 32f; repeat(9) { val m = (lo + hi) / 2f; var c = 0; for (x in a) if (x < m) c++; if (c * 2 < a.size) lo = m else hi = m }; return hi }

    /** Une nouvelle image, à l'instant [t] (ms). */
    fun push(y: FloatArray, u: FloatArray, v: FloatArray, t: Long) {
        if (head >= 0 && (t - at[head] > 700L || t <= at[head])) reset()
        val dt = if (head >= 0) (t - at[head]) / 1000f else 0f
        head = (head + 1) % RING; filled = min(RING, filled + 1); at[head] = t; last = t
        y.copyInto(yy[head]); u.copyInto(uu[head]); v.copyInto(vv[head])
        for (i in 0 until n) glow[i] *= max(0f, 1f - dt * 3.4f)
        hands.fill(0f); passer = false
        if (state == SHAKEN && t < calmFrom) { filled = 1; return }
        if (state == SHAKEN) { filled = 1; state = WARMING; return }
        if (filled < 3) return
        learn(dt)
        if (quiet < 6) return
        score.fill(0f)
        var any = compare(older(t, BACK[0]), older(t, BACK[1]))
        val slow = compare(older(t, BACK[2]), older(t, BACK[3])); any = any || slow
        if (!any) return
        if (shaken()) { shake(t); return }
        state = CALM
        clean(); habits(dt); walkers(t, dt); sort()
        for (i in 0 until n) if (hands[i] > 0f) glow[i] = 1f
    }

    /** Le bruit ordinaire de chaque case, appris en continu sur ce qui ne bouge pas. */
    private fun learn(dt: Float) {
        val p = (head - 1 + RING) % RING; val g = gain(yy[head], yy[p])
        for (i in 0 until n) tmp[i] = abs(yy[head][i] - g * yy[p][i]); val m = max(0.15f, median(tmp))
        for (i in 0 until n) pair[i] = abs(uu[head][i] - uu[p][i]) + abs(vv[head][i] - vv[p][i]); val c = max(0.15f, median(pair))
        val k = if (quiet < 6) 0.4f else min(0.12f, dt * 1.6f)
        for (i in 0 until n) {
            noise[i] += (min(tmp[i], m * 3f) - noise[i]) * k; noiseC[i] += (min(pair[i], c * 3f) - noiseC[i]) * k
            noise[i] = noise[i].coerceIn(m * 0.7f, m * 3f); noiseC[i] = noiseC[i].coerceIn(c * 0.7f, c * 3f)
        }
        quiet++
    }

    private val lo = Array(3) { FloatArray(n) }; private val hi = Array(3) { FloatArray(n) }
    /** Les valeurs qu'on trouvait dans [a] à une case près : un bord qui frémit à peine ne compte pas pour un mouvement. */
    private fun around(a: FloatArray, k: Int) {
        val l = lo[k]; val m = hi[k]
        for (y in 0 until h) for (x in 0 until w) {
            var p = Float.MAX_VALUE; var q = -Float.MAX_VALUE
            for (j in max(0, y - 1)..min(h - 1, y + 1)) for (i in max(0, x - 1)..min(w - 1, x + 1)) { val e = a[j * w + i]; if (e < p) p = e; if (e > q) q = e }
            l[y * w + x] = p; m[y * w + x] = q
        }
    }
    private fun off(x: Float, l: Float, m: Float) = if (x < l) l - x else if (x > m) x - m else 0f

    /** Ajoute à [score] ce qui diffère à la fois des images [a] et [b] (1 = au seuil). */
    private fun compare(a: Int, b: Int): Boolean {
        if (a < 0 || b < 0 || a == b) return false
        val y = yy[head]; val u = uu[head]; val v = vv[head]; pair.fill(Float.MAX_VALUE)
        for (r in intArrayOf(a, b)) {
            val g = gain(y, yy[r]); around(yy[r], 0); around(uu[r], 1); around(vv[r], 2)
            for (i in 0 until n) {
                val ty = max(MIN_Y, noise[i] * 3.4f); val tc = max(MIN_C, noiseC[i] * 2.8f)
                pair[i] = min(pair[i], max(off(y[i], g * lo[0][i], g * hi[0][i]) / ty, (off(u[i], lo[1][i], hi[1][i]) + off(v[i], lo[2][i], hi[2][i])) / tc))
            }
        }
        for (i in 0 until n) score[i] = max(score[i], pair[i])
        return true
    }

    /** L'image entière a bougé : partout où le décor a du relief, il a changé, et jusque dans les coins. */
    private fun shaken(): Boolean {
        var active = 0; for (s in score) if (s > 1f) active++
        if (active > n * 0.62f) return true
        val y = yy[head]; val bx = 6; val by = 6; var rich = 0; var moved = 0; var corners = 0; var richCorners = 0
        for (j in 0 until by) for (i in 0 until bx) {
            var tex = 0; var hit = 0
            for (cy in max(1, j * h / by) until min(h - 1, (j + 1) * h / by)) for (cx in max(1, i * w / bx) until min(w - 1, (i + 1) * w / bx)) {
                val o = cy * w + cx; val e = abs(y[o + 1] - y[o - 1]) + abs(y[o + w] - y[o - w])
                if (e > max(9f, noise[o] * 10f)) { tex++; if (score[o] > 1f) hit++ }
            }
            if (tex < 5) continue
            val on = hit > tex * 0.32f; val side = i == 0 || i == bx - 1 || j == 0
            rich++; if (on) moved++; if (side) { richCorners++; if (on) corners++ }
        }
        return rich >= 6 && moved > rich * 0.56f && richCorners >= 3 && corners > richCorners * 0.6f
    }

    /** Points isolés et lignes fines enlevés : une main est une tache pleine. */
    private fun clean() {
        for (y in 0 until h) for (x in 0 until w) {
            var c = 0
            for (j in -1..1) for (i in -1..1) { val a = x + i; val b = y + j; if (a in 0 until w && b in 0 until h && score[b * w + a] > 1f) c++ }
            tmp[y * w + x] = if (c >= 5) 1f else 0f
        }
        for (y in 0 until h) for (x in 0 until w) {
            var on = false
            for (j in -1..1) for (i in -1..1) { val a = x + i; val b = y + j; if (a in 0 until w && b in 0 until h && tmp[b * w + a] > 0f) on = true }
            solid[y * w + x] = on && score[y * w + x] > 0.8f
        }
    }

    /** Ce qui remue sans arrêt au même endroit ne compte plus. */
    private fun habits(dt: Float) {
        val k = min(1f, dt / 4f)
        for (i in 0 until n) { busy[i] += ((if (solid[i]) 1f else 0f) - busy[i]) * k; if (busy[i] > BUSY) solid[i] = false }
    }

    // ---- quelqu'un traverse le fond : une haute colonne qui avance droit devant elle
    private class Walker(var x: Float, var half: Float, val from: Float, var edge: Boolean, val born: Long) { var v = 0f; var seen = born; var sure = false; var used = false }
    private val people = ArrayList<Walker>(); private val rows = IntArray(w); private val topRow = IntArray(w); private val lowRow = IntArray(w)
    private fun walkers(t: Long, dt: Float) {
        for (x in 0 until w) { var c = 0; var a = h; var b = -1; for (y in 0 until h) if (score[y * w + x] > 1f && busy[y * w + x] < BUSY) { c++; if (y < a) a = y; b = y }; rows[x] = c; topRow[x] = a; lowRow[x] = b }
        for (p in people) { p.used = false; p.x += p.v * dt }
        val gap = (long * 0.07f).toInt(); var x = 0
        while (x < w) {
            if (rows[x] < 3) { x++; continue }
            var e = x; var last = x; var a = h; var b = -1; var sum = 0f; var c = 0f
            while (e < w && e - last <= gap) { if (rows[e] >= 3) { last = e; a = min(a, topRow[e]); b = max(b, lowRow[e]); sum += e * rows[e].toFloat(); c += rows[e] }; e++ }
            val x0 = x; val x1 = last; x = last + gap + 1
            // haute, plus haute que large, et pleine : pas deux mains l'une au-dessus de l'autre
            val high = b - a + 1; if (high < h * 0.42f || x1 - x0 > long * 0.34f || c < high * 0.7f) continue
            val mid = sum / c; val half = (x1 - x0 + 1) / 2f; val edge = x0 <= 1 || x1 >= w - 2
            val p = people.filter { !it.used }.minByOrNull { abs(it.x - mid) }?.takeIf { abs(it.x - mid) < long * 0.10f }
            if (p == null) people += Walker(mid, half, mid, edge, t).also { it.used = true }
            else {
                val age = (t - p.born) / 1000f; p.used = true; p.seen = t; p.half += (half - p.half) * 0.3f; p.x += (mid - p.x) * 0.5f
                if (age > 0.12f) { val v = (p.x - p.from) / age; p.v += (v - p.v) * 0.3f }
                val far = abs(p.x - p.from) / long; val pace = far / max(0.05f, age)
                // il a avancé d'un bon pas, toujours du même côté
                if (!p.sure && far > 0.09f && pace > 0.10f && pace < 0.62f) p.sure = true
                if (p.edge && !p.sure && age > 0.9f) p.edge = false
            }
        }
        val i = people.iterator(); while (i.hasNext()) { val p = i.next(); if (t - p.seen > (if (p.sure) 1300L else 200L) || p.x < -long * 0.15f || p.x > w + long * 0.15f) i.remove() }
    }
    private fun behind(x: Int): Boolean { for (p in people) if ((p.sure || p.edge) && abs(x + 0.5f - p.x) < max(p.half, long * 0.06f) + long * 0.045f) return true; return false }

    /** Garde les taches assez grandes ; rien dans le couloir de quelqu'un qui passe. */
    private fun sort() {
        passer = people.any { it.sure || it.edge }; label.fill(0); var id = 0
        for (s in 0 until n) {
            if (!solid[s] || label[s] != 0) continue
            id++; var top = 0; stack[top++] = s; label[s] = id; var k = 0
            while (k < top) { val o = stack[k++]; val x = o % w; val y = o / w; for (j in -1..1) for (i in -1..1) { val a = x + i; val b = y + j; if (a !in 0 until w || b !in 0 until h) continue; val q = b * w + a; if (solid[q] && label[q] == 0) { label[q] = id; stack[top++] = q } } }
            if (top < 6) continue
            for (z in 0 until top) { val o = stack[z]; if (!passer || !behind(o % w)) hands[o] = 1f }
        }
    }

    /** Milieu des cases qui bougent dans le cercle (son centre s'il n'y en a pas). */
    fun centre(cx: Float, cy: Float, r: Float, out: FloatArray) {
        var c = 0; var sx = 0f; var sy = 0f
        for (y in max(0, (cy - r).toInt())..min(h - 1, (cy + r).toInt())) for (x in max(0, (cx - r).toInt())..min(w - 1, (cx + r).toInt())) if (hands[y * w + x] > 0f) { val dx = x + 0.5f - cx; val dy = y + 0.5f - cy; if (dx * dx + dy * dy <= r * r) { c++; sx += x + 0.5f; sy += y + 0.5f } }
        out[0] = if (c == 0) cx else sx / c; out[1] = if (c == 0) cy else sy / c
    }

    /** Part du cercle (centre et rayon en cases) où une main bouge. */
    fun inside(cx: Float, cy: Float, r: Float): Float {
        var c = 0; var m = 0; val rr = r * r
        for (y in max(0, (cy - r).toInt())..min(h - 1, (cy + r).toInt())) for (x in max(0, (cx - r).toInt())..min(w - 1, (cx + r).toInt())) {
            val dx = x + 0.5f - cx; val dy = y + 0.5f - cy; if (dx * dx + dy * dy > rr) continue
            m++; if (hands[y * w + x] > 0f) c++
        }
        return if (m == 0) 0f else c.toFloat() / m
    }
}

/** Quand une main éclate une bulle : elle doit y être pour de bon (deux images de suite, ou une grande partie de la bulle d'un coup). */
internal class HandGrab {
    private val since = LongArray(16); private val rest = LongArray(16)
    fun forget(i: Int) { since[i] = 0L; rest[i] = 0L }
    /** La bulle [i] (centre et rayon en cases) est-elle touchée à l'instant [t] ? Une grosse bulle touchée se repose un peu avant de l'être encore. */
    fun hit(m: HandMotion, i: Int, cx: Float, cy: Float, r: Float, t: Long): Boolean {
        if (m.state != HandMotion.CALM || t < rest[i]) { since[i] = 0L; return false }
        val part = m.inside(cx, cy, r); val need = if (r > 8f) 0.13f else 0.19f
        if (part < need) { since[i] = 0L; return false }
        if (since[i] == 0L && part < 0.36f) { since[i] = t; return false }
        since[i] = 0L; rest[i] = t + 260L; return true
    }
}
