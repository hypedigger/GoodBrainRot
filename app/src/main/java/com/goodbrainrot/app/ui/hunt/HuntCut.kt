package com.goodbrainrot.app.ui.hunt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Un autocollant prêt à coller : image [side] x [side] à fond transparent. [cut] : l'objet a été détouré (sinon, une pastille de la photo). */
internal class Cutout(val side: Int, val px: IntArray, val cut: Boolean, val round: Boolean, val score: Float)

/**
 * Découpe l'objet visé, sans aucun modèle à télécharger : on compare chaque point aux couleurs de l'objet et à celles du bord de
 * la fenêtre, et une coupe minimale passe là où l'image change le plus (la méthode « GrabCut »). Trois tailles de fenêtre sont
 * essayées ; on garde la plus nette. Si aucune ne l'est, l'autocollant est une pastille aux bords arrondis autour du point visé.
 */
internal object Scissors {
    private const val N = 88
    const val SIDE = 384
    private const val GOOD = 0.56f

    /** Ce qui reste de l'objet dans une fenêtre carrée de côté [size] posée en ([x0], [y0]) dans la photo. */
    private class Try(val x0: Float, val y0: Float, val size: Float, val mask: BooleanArray, val score: Float, val round: Boolean)

    /** [ax], [ay], [ar] : le viseur dans la photo. [tint] : la lumière de la pièce, pour des couleurs franches sur l'autocollant. */
    fun cut(p: Photo, ax: Float, ay: Float, ar: Float, tint: Light = Light.NONE): Cutout {
        val m = min(p.w, p.h).toFloat(); var best: Try? = null
        for (k in floatArrayOf(0.96f, 0.68f, 0.46f, 0.3f)) { val s = max(m * k, ar * 2.6f).coerceAtMost(m); val t = attempt(p, ax, ay, ar, s) ?: continue; if (best == null || t.score > best.score + 0.02f) best = t; if (t.score > 0.86f) break }
        val b = best; return if (b != null && b.score >= GOOD) print(p, b, tint) else patch(p, ax, ay, max(ar * 2.7f, m * 0.21f), tint, b?.score ?: 0f)
    }

    /** L'objet visé est-il rond ? Seulement si son contour est net : un mur ne l'est jamais. */
    fun round(p: Photo, ax: Float, ay: Float, ar: Float): Boolean {
        val m = min(p.w, p.h).toFloat(); for (k in floatArrayOf(0.96f, 0.6f)) { val t = attempt(p, ax, ay, ar, max(m * k, ar * 2.6f).coerceAtMost(m)) ?: continue; if (t.score > 0.74f) return t.round }
        return false
    }

    // ------------------------------------------------------------------ une fenêtre
    private fun attempt(p: Photo, ax: Float, ay: Float, ar: Float, size: Float): Try? {
        val x0 = (ax - size / 2f).coerceIn(0f, p.w - size); val y0 = (ay - size / 2f).coerceIn(0f, p.h - size); val cell = size / N
        val f = features(p, x0, y0, cell, N); val n = N * N; val cx = (ax - x0) / cell; val cy = (ay - y0) / cell; val cr = (ar / cell).coerceAtLeast(3f)
        // les points sûrs : le bord de la fenêtre n'est pas l'objet, le milieu du viseur l'est (sauf un reflet ou un motif différent)
        val fixed = ByteArray(n); val seed = ArrayList<Int>()
        for (i in 0 until n) { val x = i % N; val y = i / N; if (x < 2 || y < 2 || x >= N - 2 || y >= N - 2) fixed[i] = 2 else if (hypot(x + 0.5f - cx, y + 0.5f - cy) < cr * 0.8f) seed += i }
        if (seed.size < 9) return null
        val mid = FloatArray(3) { c -> val v = seed.map { f[it * 3 + c] }.sorted(); v[v.size / 2] }
        for (i in seed) if (gap(f, i, mid) < 14f) fixed[i] = 1
        val label = BooleanArray(n)
        // le premier partage : plus proche du viseur que du bord ?
        val edge = ArrayList<Int>(); for (i in 0 until n) if (fixed[i].toInt() == 2) edge += i
        val far = Mix.learn(f, edge, 5) ?: return null
        val inner = (0 until n).filter { fixed[it].toInt() != 2 && (fixed[it].toInt() == 1 || far.cost(f, it) > 7.5f && hypot(it % N - cx, it / N - cy) < N * 0.42f) }
        var fg = Mix.learn(f, inner, 5) ?: return null; var bg = far
        val beta = contrast(f, N); val flow = Cut(n)
        for (round in 0 until 4) {
            flow.reset()
            for (i in 0 until n) {
                val x = i % N; val y = i / N
                when (fixed[i].toInt()) { 1 -> flow.tie(i, 900f, 0f); 2 -> flow.tie(i, 0f, 900f)
                    else -> {   // un léger penchant : au centre, plutôt l'objet ; au loin, plutôt le reste
                        val d = hypot(x - cx, y - cy) / N; val lean = (0.30f - d) * 2.2f
                        flow.tie(i, bg.cost(f, i).coerceIn(0f, 30f) + max(lean, 0f), fg.cost(f, i).coerceIn(0f, 30f) + max(-lean, 0f)) } }
                if (x + 1 < N) flow.link(i, i + 1, wall(f, i, i + 1, beta, 1f)); if (y + 1 < N) flow.link(i, i + N, wall(f, i, i + N, beta, 1f))
                if (x + 1 < N && y + 1 < N) flow.link(i, i + N + 1, wall(f, i, i + N + 1, beta, 0.7071f)); if (x > 0 && y + 1 < N) flow.link(i, i + N - 1, wall(f, i, i + N - 1, beta, 0.7071f))
            }
            flow.run(); var moved = 0; for (i in 0 until n) { val v = flow.inside(i); if (v != label[i]) { label[i] = v; moved++ } }
            if (moved < n / 400) break
            if (round < 3) { fg = Mix.learn(f, (0 until n).filter { label[it] }, 5) ?: return null; bg = Mix.learn(f, (0 until n).filter { !label[it] }, 5) ?: return null }
        }
        // les points sûrs du viseur, en un seul morceau, sans trous
        val main = tidy(label, N, seed.firstOrNull { label[it] && fixed[it].toInt() == 1 } ?: return null)
        val s = judge(f, main, N, cx, cy) ?: return null
        // la couleur visée doit tenir une bonne place : sinon, c'est l'objet avec tout son voisinage
        var all = 0; var same = 0; for (i in main.indices) if (main[i]) { all++; if (hypot(f[i * 3 + 1] - mid[1], f[i * 3 + 2] - mid[2]) + 0.25f * abs(f[i * 3] - mid[0]) < 11f) same++ }
        return Try(x0, y0, size, main, s * (0.5f + 0.5f * (same / (all * 0.5f)).coerceAtMost(1f)), rounded(main, N))
    }

    /** Trois nombres par case : clarté (qui compte moins : une ombre ne fait pas un objet), et les deux axes de couleur. */
    private fun features(p: Photo, x0: Float, y0: Float, cell: Float, n: Int): FloatArray {
        val f = FloatArray(n * n * 3); val k = max(1, cell.toInt()).coerceAtMost(3)
        for (j in 0 until n) for (i in 0 until n) {
            var r = 0f; var g = 0f; var b = 0f
            for (v in 0 until k) for (u in 0 until k) { val x = (x0 + (i + (u + 0.5f) / k) * cell).toInt().coerceIn(0, p.w - 1); val y = (y0 + (j + (v + 0.5f) / k) * cell).toInt().coerceIn(0, p.h - 1); val c = p.px[y * p.w + x]; r += Lab.LINEAR[(c shr 16) and 255]; g += Lab.LINEAR[(c shr 8) and 255]; b += Lab.LINEAR[c and 255] }
            val q = Lab.of(r / (k * k), g / (k * k), b / (k * k)); val o = (j * n + i) * 3; f[o] = q.l * 62f; f[o + 1] = q.a * 200f; f[o + 2] = q.b * 200f
        }
        return f
    }
    private fun gap(f: FloatArray, i: Int, c: FloatArray): Float { val a = f[i * 3] - c[0]; val b = f[i * 3 + 1] - c[1]; val d = f[i * 3 + 2] - c[2]; return sqrt(a * a + b * b + d * d) }
    private fun gap2(f: FloatArray, i: Int, j: Int): Float { val a = f[i * 3] - f[j * 3]; val b = f[i * 3 + 1] - f[j * 3 + 1]; val d = f[i * 3 + 2] - f[j * 3 + 2]; return a * a + b * b + d * d }
    private fun contrast(f: FloatArray, n: Int): Float { var s = 0f; var k = 0; for (y in 0 until n - 1) for (x in 0 until n - 1) { val i = y * n + x; s += gap2(f, i, i + 1) + gap2(f, i, i + n); k += 2 }; return 1f / (2f * max(s / k, 0.6f)) }
    private fun wall(f: FloatArray, i: Int, j: Int, beta: Float, k: Float) = k * (1.2f + 21f * exp(-beta * gap2(f, i, j)))

    /** Garde le morceau qui contient [from], bouche ses trous, retire les fils d'un point. */
    private fun tidy(src: BooleanArray, n: Int, from: Int): BooleanArray {
        var m = src
        // ouverture légère : un câble ou une ombre fine ne reste pas accroché
        val thin = BooleanArray(n * n) { i -> val x = i % n; val y = i / n; m[i] && x > 0 && y > 0 && x < n - 1 && y < n - 1 && m[i - 1] && m[i + 1] && m[i - n] && m[i + n] }
        if (thin[from]) { val core = piece(thin, n, from); val out = BooleanArray(n * n); for (i in core.indices) if (core[i]) { out[i] = true; out[i - 1] = true; out[i + 1] = true; out[i - n] = true; out[i + n] = true }; handles(m, out, n); m = out } else m = piece(m, n, from)
        val back = BooleanArray(n * n) { !m[it] }; val outside = BooleanArray(n * n); val q = IntArray(n * n); var h = 0; var t = 0
        fun see(i: Int) { if (back[i] && !outside[i]) { outside[i] = true; q[t++] = i } }
        for (k in 0 until n) { see(k); see((n - 1) * n + k); see(k * n); see(k * n + n - 1) }
        while (h < t) { val i = q[h++]; val x = i % n; if (x > 0) see(i - 1); if (x < n - 1) see(i + 1); if (i >= n) see(i - n); if (i < n * (n - 1)) see(i + n) }
        return BooleanArray(n * n) { !outside[it] }
    }
    /** Rend à l'objet [out] les parties fines de [m] qui le touchent en deux endroits éloignés : l'anse d'une tasse, d'un panier. */
    private fun handles(m: BooleanArray, out: BooleanArray, n: Int) {
        val seen = BooleanArray(n * n); val body = out.copyOf()
        for (s in m.indices) { if (!m[s] || body[s] || seen[s]) continue
            val part = ArrayList<Int>(); val touch = ArrayList<Int>(); part += s; seen[s] = true; var h = 0
            while (h < part.size) { val i = part[h++]; val x = i % n; val y = i / n; var near = false
                for (d in DIRS) { val u = x + d[0]; val v = y + d[1]; if (u < 0 || v < 0 || u >= n || v >= n) continue; val j = v * n + u; if (body[j]) near = true else if (m[j] && !seen[j]) { seen[j] = true; part += j } }
                if (near) touch += i }
            if (part.size < 8) continue; var span = 0f; for (a in touch) for (b in touch) span = max(span, hypot((a % n - b % n).toFloat(), (a / n - b / n).toFloat()))
            if (span > 7f) for (i in part) out[i] = true }
    }
    private fun piece(m: BooleanArray, n: Int, from: Int): BooleanArray {
        val out = BooleanArray(n * n); val q = IntArray(n * n); var h = 0; var t = 0; fun see(i: Int) { if (m[i] && !out[i]) { out[i] = true; q[t++] = i } }
        see(from); while (h < t) { val i = q[h++]; val x = i % n; if (x > 0) see(i - 1); if (x < n - 1) see(i + 1); if (i >= n) see(i - n); if (i < n * (n - 1)) see(i + n) }
        return out
    }

    /** De 0 à 1 : le contour suit-il un vrai bord de l'objet, tout autour, sans toucher la fenêtre ni partir en dentelle ? */
    private fun judge(f: FloatArray, m: BooleanArray, n: Int, cx: Float, cy: Float): Float? {
        var area = 0; var rim = 0; var sharp = 0f; var side = 0; var len = 0f
        for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; if (!m[i]) continue; area++
            var open = 0; for (d in DIRS) { val u = x + d[0]; val v = y + d[1]; if (u < 0 || v < 0 || u >= n || v >= n || !m[v * n + u]) open++ }
            if (open == 0) continue; rim++; len += if (open == 1) 1f else 1.4142f
            if (x <= 3 || y <= 3 || x >= n - 4 || y >= n - 4) { side++; continue }
            // de part et d'autre du bord, à deux cases : la couleur change-t-elle ?
            var gx = 0f; var gy = 0f; for (v in -2..2) for (u in -2..2) if (m[((y + v).coerceIn(0, n - 1)) * n + (x + u).coerceIn(0, n - 1)]) { gx -= u; gy -= v }
            val g = hypot(gx, gy); if (g < 0.5f) continue; val ox = gx / g; val oy = gy / g
            val a = (y - oy * 1.6f).roundToInt().coerceIn(0, n - 1) * n + (x - ox * 1.6f).roundToInt().coerceIn(0, n - 1); val b = (y + oy * 2.4f).roundToInt().coerceIn(0, n - 1) * n + (x + ox * 2.4f).roundToInt().coerceIn(0, n - 1)
            sharp += ((sqrt(gap2(f, a, b)) - 2.5f) / 6.5f).coerceIn(0f, 1f)
        }
        if (area < n * n / 60 || rim < 12) return null
        val crisp = sharp / rim; val touch = side / rim.toFloat(); val lace = len * len / (4f * PI.toFloat() * area); val part = area / (n * n).toFloat()
        // un objet bien visé est autour du viseur : son centre n'en est pas trop loin
        var sx = 0f; var sy = 0f; for (i in m.indices) if (m[i]) { sx += i % n; sy += i / n }; val off = hypot(sx / area - cx, sy / area - cy) / n
        return crisp * (1f - 2.2f * touch).coerceIn(0f, 1f) * (1f - ((lace - 2.2f) / 5f).coerceIn(0f, 0.7f)) * (1f - ((part - 0.62f) / 0.25f).coerceIn(0f, 0.8f)) * (1f - ((off - 0.16f) / 0.3f).coerceIn(0f, 0.6f)) * ((part - 0.012f) / 0.03f).coerceIn(0.4f, 1f)
    }
    private val DIRS = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))

    /** Rond comme une balle ou une assiette vue de face : l'objet remplit son cercle, et tous ses rayons se ressemblent. */
    private fun rounded(m: BooleanArray, n: Int): Boolean {
        var a = 0; var sx = 0f; var sy = 0f; for (i in m.indices) if (m[i]) { a++; sx += i % n; sy += i / n }; if (a < 120) return false
        val cx = sx / a; val cy = sy / a; val r = sqrt(a / PI.toFloat()); var worst = 0f; var sum = 0f; var k = 0
        for (q in 0 until 72) { val t = q * PI.toFloat() / 36f; var d = 0f; while (d < n) { val x = (cx + d * kotlin.math.cos(t)).roundToInt(); val y = (cy + d * kotlin.math.sin(t)).roundToInt(); if (x < 0 || y < 0 || x >= n || y >= n || !m[y * n + x]) break; d += 0.5f }
            val e = abs(d - r) / r; worst = max(worst, e); sum += e * e; k++ }
        return sqrt(sum / k) < 0.062f && worst < 0.17f
    }

    // ------------------------------------------------------------------ l'autocollant
    private fun print(p: Photo, t: Try, tint: Light): Cutout {
        // la fenêtre, resserrée autour de l'objet
        var x1 = N; var y1 = N; var x2 = 0; var y2 = 0; for (i in t.mask.indices) if (t.mask[i]) { val x = i % N; val y = i / N; x1 = min(x1, x); x2 = max(x2, x); y1 = min(y1, y); y2 = max(y2, y) }
        val cell = t.size / N; val w = (x2 - x1 + 1) * cell; val h = (y2 - y1 + 1) * cell; val frame = max(w, h) / (1f - 2f * MARGIN); val ox = t.x0 + (x1 + x2 + 1) / 2f * cell - frame / 2f; val oy = t.y0 + (y1 + y2 + 1) / 2f * cell - frame / 2f
        // le masque, agrandi et lissé : de vraies courbes, pas des marches d'escalier
        val soft = blur(FloatArray(N * N) { if (t.mask[it]) 1f else 0f }, N, 1.05f); val a = FloatArray(SIDE * SIDE); val u = frame / SIDE
        for (y in 0 until SIDE) for (x in 0 until SIDE) { val gx = (ox + (x + 0.5f) * u - t.x0) / cell - 0.5f; val gy = (oy + (y + 0.5f) * u - t.y0) / cell - 0.5f; a[y * SIDE + x] = sample(soft, N, gx, gy) }
        val fine = refine(p, a, ox, oy, u)
        return Cutout(SIDE, paint(p, fine, ox, oy, u, tint), true, t.round, t.score)
    }

    /** Une seconde coupe, fine, dans une bande étroite autour du premier contour. */
    private fun refine(p: Photo, a: FloatArray, ox: Float, oy: Float, u: Float): FloatArray {
        val n = SIDE / 2; val cell = u * 2f; if (cell < 0.45f) return edge(a, SIDE, 0.52f)
        val f = features(p, ox, oy, cell, n); val g = FloatArray(n * n) { i -> val x = i % n * 2; val y = i / n * 2; (a[y * SIDE + x] + a[y * SIDE + x + 1] + a[(y + 1) * SIDE + x] + a[(y + 1) * SIDE + x + 1]) / 4f }
        // la photo ne couvre peut-être pas toute la vignette : dehors, rien
        val out = BooleanArray(n * n) { i -> val x = ox + (i % n + 0.5f) * cell; val y = oy + (i / n + 0.5f) * cell; x < 0f || y < 0f || x >= p.w || y >= p.h }
        val inn = ArrayList<Int>(); val off = ArrayList<Int>(); for (i in 0 until n * n) { if (g[i] in 0.55f..0.97f) inn += i; if (g[i] in 0.03f..0.45f && !out[i]) off += i }
        val fg = Mix.learn(f, inn, 5) ?: return edge(a, SIDE, 0.52f); val bg = Mix.learn(f, off, 5) ?: return edge(a, SIDE, 0.52f)
        val beta = contrast(f, n); val flow = Cut(n * n); flow.reset()
        for (i in 0 until n * n) { val x = i % n; val y = i / n
            if (out[i] || g[i] < 0.03f) flow.tie(i, 0f, 900f) else if (g[i] > 0.97f) flow.tie(i, 900f, 0f)
            else { val lean = (g[i] - 0.5f) * 9f; flow.tie(i, bg.cost(f, i).coerceIn(0f, 14f) + max(lean, 0f), fg.cost(f, i).coerceIn(0f, 14f) + max(-lean, 0f)) }
            if (x + 1 < n) flow.link(i, i + 1, wall(f, i, i + 1, beta, 1f)); if (y + 1 < n) flow.link(i, i + n, wall(f, i, i + n, beta, 1f))
            if (x + 1 < n && y + 1 < n) flow.link(i, i + n + 1, wall(f, i, i + n + 1, beta, 0.7071f)); if (x > 0 && y + 1 < n) flow.link(i, i + n - 1, wall(f, i, i + n - 1, beta, 0.7071f)) }
        flow.run(); val m = BooleanArray(n * n) { flow.inside(it) }; val from = m.indices.filter { m[it] && g[it] > 0.9f }.minByOrNull { abs(it % n - n / 2) + abs(it / n - n / 2) } ?: return edge(a, SIDE, 0.52f)
        val clean = tidy(m, n, from); val s = blur(FloatArray(n * n) { if (clean[it]) 1f else 0f }, n, 1.9f)
        val big = FloatArray(SIDE * SIDE) { i -> sample(s, n, (i % SIDE + 0.5f) / 2f - 0.5f, (i / SIDE + 0.5f) / 2f - 0.5f) }
        // le bord rentre d'un cheveu : pas de liseré du fond sur l'autocollant
        return edge(big, SIDE, 0.60f)
    }
    private fun edge(a: FloatArray, n: Int, at: Float) = FloatArray(n * n) { ((a[it] - at) / 0.20f + 0.5f).coerceIn(0f, 1f) }

    /** Pas de contour net : la photo elle-même, dans une forme douce. */
    private fun patch(p: Photo, ax: Float, ay: Float, r: Float, tint: Light, score: Float): Cutout {
        val k = r.coerceAtMost(min(p.w, p.h) / 2f - 1f); val cx = ax.coerceIn(k, p.w - k); val cy = ay.coerceIn(k, p.h - k); val u = 2f * k / (1f - 2f * MARGIN) / SIDE; val c = SIDE / 2f
        val a = FloatArray(SIDE * SIDE) { i -> val x = abs(i % SIDE + 0.5f - c) * u / k; val y = abs(i / SIDE + 0.5f - c) * u / k; ((1f - (x.pow(2.7f) + y.pow(2.7f)).pow(1f / 2.7f)) * k / u + 0.5f).coerceIn(0f, 1f) }
        return Cutout(SIDE, paint(p, a, cx - c * u, cy - c * u, u, tint), false, false, score)
    }

    private const val MARGIN = 0.085f
    private const val RIM = SIDE * 0.034f

    /** La photo dans le masque [a], le bord blanc autour, et une ombre légère. */
    private fun paint(p: Photo, a: FloatArray, ox: Float, oy: Float, u: Float, tint: Light): IntArray {
        val n = SIDE; val d = distance(BooleanArray(n * n) { a[it] >= 0.5f }, n)
        // le papier : tout ce qui est à moins de RIM de l'objet ; les creux étroits se remplissent, comme sur un vrai autocollant
        val fill = RIM * 0.9f; val e = distance(BooleanArray(n * n) { d[it] > RIM + fill }, n); val paper = FloatArray(n * n) { (e[it] - fill + 0.5f).coerceIn(0f, 1f) }
        val shade = blur(paper, n, n * 0.012f); val out = IntArray(n * n); val dy = (n * 0.012f).toInt()
        // des couleurs franches : la lumière de la pièce en partie corrigée, et une photo sombre un peu éclaircie
        val l = tint.part(0.7f); val seen = ArrayList<Float>(); for (i in a.indices step 37) if (a[i] > 0.9f) { val c = at(p, ox + (i % n + 0.5f) * u, oy + (i / n + 0.5f) * u); seen += max(c[0] * l.r, max(c[1] * l.g, c[2] * l.b)) }
        seen.sort(); val top = if (seen.isEmpty()) 1f else seen[(seen.size * 0.92f).toInt().coerceAtMost(seen.size - 1)]; val lift = (0.72f / max(top, 0.05f)).coerceIn(1f, 1.9f)
        for (i in 0 until n * n) {
            val x = i % n; val y = i / n; val w = paper[i]; val sh = (if (y >= dy) shade[i - dy * n] else 0f) * 0.30f
            var r = 0.995f; var g = 0.985f; var b = 0.965f; val k = a[i]
            if (k > 0f) { val c = at(p, ox + (x + 0.5f) * u, oy + (y + 0.5f) * u); r += (Lab.gamma(c[0] * l.r * lift) / 255f - r) * k; g += (Lab.gamma(c[1] * l.g * lift) / 255f - g) * k; b += (Lab.gamma(c[2] * l.b * lift) / 255f - b) * k }
            val al = w + sh * (1f - w); if (al < 0.004f) continue; val q = w / al      // (l'ombre est d'un violet très sombre)
            out[i] = ((al * 255f + 0.5f).toInt() shl 24) or (((r * q + 0.16f * (1f - q)) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 16) or (((g * q + 0.10f * (1f - q)) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 8) or ((b * q + 0.24f * (1f - q)) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        return out
    }
    private fun at(p: Photo, x: Float, y: Float): FloatArray {
        val fx = (x - 0.5f).coerceIn(0f, p.w - 1.001f); val fy = (y - 0.5f).coerceIn(0f, p.h - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val u = fx - i; val v = fy - j; val out = FloatArray(3)
        for (q in 0..3) { val c = p.px[(j + q / 2).coerceAtMost(p.h - 1) * p.w + (i + q % 2).coerceAtMost(p.w - 1)]; val w = (if (q % 2 == 0) 1f - u else u) * (if (q < 2) 1f - v else v); out[0] += Lab.LINEAR[(c shr 16) and 255] * w; out[1] += Lab.LINEAR[(c shr 8) and 255] * w; out[2] += Lab.LINEAR[c and 255] * w }
        return out
    }
    private fun sample(a: FloatArray, n: Int, x: Float, y: Float): Float {
        if (x <= -1f || y <= -1f || x >= n || y >= n) return 0f; val i = kotlin.math.floor(x).toInt(); val j = kotlin.math.floor(y).toInt(); val u = x - i; val v = y - j
        fun g(p: Int, q: Int) = if (p < 0 || q < 0 || p >= n || q >= n) 0f else a[q * n + p]
        return (g(i, j) * (1 - u) + g(i + 1, j) * u) * (1 - v) + (g(i, j + 1) * (1 - u) + g(i + 1, j + 1) * u) * v
    }
    private fun blur(a: FloatArray, n: Int, s: Float): FloatArray {
        val r = max(1, (s * 2.6f).toInt()); val k = FloatArray(r + 1) { exp(-it * it / (2f * s * s)) }; var sum = k[0]; for (i in 1..r) sum += 2 * k[i]; for (i in 0..r) k[i] /= sum
        val t = FloatArray(n * n); val o = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) { var v = a[y * n + x] * k[0]; for (i in 1..r) v += k[i] * ((if (x >= i) a[y * n + x - i] else 0f) + (if (x + i < n) a[y * n + x + i] else 0f)); t[y * n + x] = v }
        for (y in 0 until n) for (x in 0 until n) { var v = t[y * n + x] * k[0]; for (i in 1..r) v += k[i] * ((if (y >= i) t[(y - i) * n + x] else 0f) + (if (y + i < n) t[(y + i) * n + x] else 0f)); o[y * n + x] = v }
        return o
    }
    /** Distance de chaque point à la forme (0 dedans), exacte (Felzenszwalb et Huttenlocher). */
    private fun distance(m: BooleanArray, n: Int): FloatArray {
        val d = FloatArray(n * n) { if (m[it]) 0f else 1e9f }; val f = FloatArray(n); val v = IntArray(n); val z = FloatArray(n + 1)
        fun line(at: Int, step: Int) { for (i in 0 until n) f[i] = d[at + i * step]; var k = 0; v[0] = 0; z[0] = -1e18f; z[1] = 1e18f
            for (q in 1 until n) { var s: Float; while (true) { val p = v[k]; s = ((f[q] + q * q) - (f[p] + p * p)) / (2f * (q - p)); if (s <= z[k] && k > 0) k-- else break }; k++; v[k] = q; z[k] = s; z[k + 1] = 1e18f }
            k = 0; for (q in 0 until n) { while (z[k + 1] < q) k++; val p = v[k]; d[at + q * step] = (q - p) * (q - p) + f[p] } }
        for (x in 0 until n) line(x, n); for (y in 0 until n) line(y * n, 1)
        for (i in d.indices) d[i] = sqrt(d[i]); return d
    }
}

/** Les couleurs d'une zone, résumées par quelques taches (mélange de gaussiennes). [cost] : à quel point un point n'y ressemble pas. */
internal class Mix private constructor(private val k: Int, private val mean: FloatArray, private val inv: FloatArray, private val base: FloatArray) {
    fun cost(f: FloatArray, i: Int): Float {
        var best = 1e9f
        for (c in 0 until k) { val a = f[i * 3] - mean[c * 3]; val b = f[i * 3 + 1] - mean[c * 3 + 1]; val d = f[i * 3 + 2] - mean[c * 3 + 2]; val o = c * 6
            val q = a * a * inv[o] + b * b * inv[o + 1] + d * d * inv[o + 2] + 2f * (a * b * inv[o + 3] + a * d * inv[o + 4] + b * d * inv[o + 5]); best = min(best, base[c] + q / 2f) }
        return best
    }
    companion object {
        fun learn(f: FloatArray, at: List<Int>, want: Int): Mix? {
            if (at.size < 8) return null; val step = max(1, at.size / 1400); val pts = IntArray((at.size + step - 1) / step) { at[it * step] }; val n = pts.size; val k = min(want, n / 6).coerceAtLeast(1)
            // les centres : chacun le plus loin possible des précédents, puis quelques tours de regroupement
            val c = FloatArray(k * 3); val near = FloatArray(n) { 1e9f }; var pick = pts[n / 2]
            for (q in 0 until k) { for (j in 0..2) c[q * 3 + j] = f[pick * 3 + j]; var far = -1f; for (i in 0 until n) { val d = dist(f, pts[i], c, q); if (d < near[i]) near[i] = d; val s = min(near[i], 900f) * (1f + (i * 7919 % 97) / 400f); if (s > far) { far = s; pick = pts[i] } } }
            val own = IntArray(n)
            for (t in 0 until 6) { val s = FloatArray(k * 3); val m = IntArray(k); for (i in 0 until n) { var b = 0; var bd = 1e9f; for (q in 0 until k) { val d = dist(f, pts[i], c, q); if (d < bd) { bd = d; b = q } }; own[i] = b; m[b]++; for (j in 0..2) s[b * 3 + j] += f[pts[i] * 3 + j] }; for (q in 0 until k) if (m[q] > 0) for (j in 0..2) c[q * 3 + j] = s[q * 3 + j] / m[q] }
            val cov = FloatArray(k * 6); val m = IntArray(k)
            for (i in 0 until n) { val q = own[i]; m[q]++; val a = f[pts[i] * 3] - c[q * 3]; val b = f[pts[i] * 3 + 1] - c[q * 3 + 1]; val d = f[pts[i] * 3 + 2] - c[q * 3 + 2]; val o = q * 6; cov[o] += a * a; cov[o + 1] += b * b; cov[o + 2] += d * d; cov[o + 3] += a * b; cov[o + 4] += a * d; cov[o + 5] += b * d }
            val keep = (0 until k).filter { m[it] >= max(3, n / 200) }; if (keep.isEmpty()) return null
            val mean = FloatArray(keep.size * 3); val inv = FloatArray(keep.size * 6); val base = FloatArray(keep.size)
            for ((r, q) in keep.withIndex()) { for (j in 0..2) mean[r * 3 + j] = c[q * 3 + j]; val o = q * 6; val w = 1f / m[q]
                val a = cov[o] * w + 2.2f; val b = cov[o + 1] * w + 1.6f; val d = cov[o + 2] * w + 1.6f; val ab = cov[o + 3] * w; val ad = cov[o + 4] * w; val bd = cov[o + 5] * w
                val det = a * (b * d - bd * bd) - ab * (ab * d - bd * ad) + ad * (ab * bd - b * ad); val e = r * 6; val v = 1f / max(det, 1e-3f)
                inv[e] = (b * d - bd * bd) * v; inv[e + 1] = (a * d - ad * ad) * v; inv[e + 2] = (a * b - ab * ab) * v; inv[e + 3] = (ad * bd - ab * d) * v; inv[e + 4] = (ab * bd - ad * b) * v; inv[e + 5] = (ab * ad - a * bd) * v
                base[r] = 0.5f * ln(max(det, 1e-3f)) - ln(m[q] / n.toFloat()) }
            return Mix(keep.size, mean, inv, base)
        }
        private fun dist(f: FloatArray, i: Int, c: FloatArray, q: Int): Float { val a = f[i * 3] - c[q * 3]; val b = f[i * 3 + 1] - c[q * 3 + 1]; val d = f[i * 3 + 2] - c[q * 3 + 2]; return a * a + b * b + d * d }
    }
}

/** Coupe minimale entre l'objet et le reste, par chemins augmentants (deux arbres qui se cherchent : Boykov et Kolmogorov). */
internal class Cut(private val n: Int) {
    private val first = IntArray(n); private val next = IntArray(n * 8 + 8); private val to = IntArray(n * 8 + 8); private val cap = FloatArray(n * 8 + 8); private var arcs = 0
    private val rest = FloatArray(n)                       // reste vers la source (positif) ou vers le puits (négatif)
    private val tree = ByteArray(n); private val up = IntArray(n); private val dist = IntArray(n); private val stamp = IntArray(n); private var time = 0
    private val queue = IntArray(n + 1); private val waiting = BooleanArray(n); private var qh = 0; private var qt = 0
    private val orphans = ArrayDeque<Int>()

    fun reset() { first.fill(-1); arcs = 0; rest.fill(0f) }
    /** Ce qu'il en coûte de ranger [i] ailleurs que dans l'objet ([object_]), ou ailleurs que dans le reste ([other]). */
    fun tie(i: Int, object_: Float, other: Float) { rest[i] = object_ - other }
    fun link(a: Int, b: Int, c: Float) { arc(a, b, c); arc(b, a, c) }
    private fun arc(a: Int, b: Int, c: Float) { to[arcs] = b; cap[arcs] = c; next[arcs] = first[a]; first[a] = arcs++ }
    fun inside(i: Int) = tree[i].toInt() == 1

    private fun wake(i: Int) { if (!waiting[i]) { waiting[i] = true; queue[qt] = i; qt = (qt + 1) % queue.size } }
    fun run() {
        tree.fill(0); up.fill(NONE); waiting.fill(false); qh = 0; qt = 0; stamp.fill(0); dist.fill(0); time = 0
        for (i in 0 until n) if (rest[i] != 0f) { tree[i] = if (rest[i] > 0f) 1 else 2; up[i] = ROOT; dist[i] = 1; wake(i) }
        var now = -1
        while (true) {
            var i = now; now = -1
            if (i < 0 || tree[i].toInt() == 0) { i = -1; while (qh != qt) { val q = queue[qh]; qh = (qh + 1) % queue.size; waiting[q] = false; if (tree[q].toInt() != 0) { i = q; break } }; if (i < 0) break }
            // l'arbre grandit jusqu'à toucher l'autre
            var bridge = -1; val mine = tree[i]; var a = first[i]
            while (a >= 0) {
                if ((if (mine.toInt() == 1) cap[a] else cap[a xor 1]) > 0f) { val j = to[a]
                    if (tree[j].toInt() == 0) { tree[j] = mine; up[j] = a xor 1; stamp[j] = stamp[i]; dist[j] = dist[i] + 1; wake(j) }
                    else if (tree[j] != mine) { bridge = if (mine.toInt() == 1) a else a xor 1; break }
                    else if (stamp[j] <= stamp[i] && dist[j] > dist[i] && up[j] != ROOT) { up[j] = a xor 1; stamp[j] = stamp[i]; dist[j] = dist[i] + 1 } }
                a = next[a]
            }
            time++
            if (bridge >= 0) { now = i; push(bridge); while (orphans.isNotEmpty()) adopt(orphans.removeFirst()) }
        }
    }
    private fun push(b: Int) {
        var m = cap[b]; var i = to[b xor 1]
        while (up[i] != ROOT) { val a = up[i]; m = min(m, cap[a xor 1]); i = to[a] }; m = min(m, rest[i])
        i = to[b]; while (up[i] != ROOT) { val a = up[i]; m = min(m, cap[a]); i = to[a] }; m = min(m, -rest[i])
        cap[b] -= m; cap[b xor 1] += m
        i = to[b xor 1]; while (up[i] != ROOT) { val a = up[i]; cap[a] += m; cap[a xor 1] -= m; val o = to[a]; if (cap[a xor 1] <= EPS) { cap[a xor 1] = 0f; up[i] = NONE; orphans.addFirst(i) }; i = o }
        rest[i] -= m; if (rest[i] <= EPS) { rest[i] = 0f; up[i] = NONE; orphans.addFirst(i) }
        i = to[b]; while (up[i] != ROOT) { val a = up[i]; cap[a xor 1] += m; cap[a] -= m; val o = to[a]; if (cap[a] <= EPS) { cap[a] = 0f; up[i] = NONE; orphans.addFirst(i) }; i = o }
        rest[i] += m; if (rest[i] >= -EPS) { rest[i] = 0f; up[i] = NONE; orphans.addFirst(i) }
    }
    /** Un point détaché cherche un nouveau parent dans son arbre, au plus près de la racine ; sinon il redevient libre. */
    private fun adopt(i: Int) {
        val mine = tree[i].toInt(); var best = NONE; var bd = Int.MAX_VALUE; var a = first[i]
        while (a >= 0) { val j = to[a]
            if ((if (mine == 1) cap[a xor 1] else cap[a]) > 0f && tree[j].toInt() == mine && up[j] != NONE) {
                var d = 0; var q = j; var ok = true
                while (true) { if (stamp[q] == time) { d += dist[q]; break }; val u = up[q]; d++; if (u == ROOT) { stamp[q] = time; dist[q] = 1; break }; if (u == NONE) { ok = false; break }; q = to[u] }
                if (ok) { if (d < bd) { best = a; bd = d }; q = j; var e = d; while (stamp[q] != time) { stamp[q] = time; dist[q] = e--; q = to[up[q]] } } }
            a = next[a] }
        if (best != NONE) { up[i] = best; stamp[i] = time; dist[i] = bd + 1; return }
        a = first[i]
        while (a >= 0) { val j = to[a]
            if (tree[j].toInt() == mine) { if ((if (mine == 1) cap[a xor 1] else cap[a]) > 0f) wake(j); val u = up[j]; if (u != ROOT && u != NONE && to[u] == i) { up[j] = NONE; orphans.addLast(j) } }
            a = next[a] }
        tree[i] = 0
    }
    private companion object { const val NONE = -2; const val ROOT = -1; const val EPS = 1e-4f }
}
